# Deploying to AWS (EC2 + RDS)

This puts the tracker on AWS so it collects WoW: Forever prices 24/7, even when
your PC is off. It takes about 45 minutes the first time.

```
            your PC / addon updater
                     |
                     |  HTTP :8080
                     v
  +------------- AWS (one region, e.g. us-east-1) ---------------+
  |                                                               |
  |   EC2 server (Ubuntu, 1 GB)            RDS (managed Postgres) |
  |   +-------------------------+   5432   +-------------------+  |
  |   |  app container  --------+--------->|  ahtracker DB     |  |
  |   |  redis container        |          |  (private: no     |  |
  |   +-------------------------+          |   internet access)|  |
  |        ^ pulls image                   +-------------------+  |
  +--------|------------------------------------------------------+
           |
   ghcr.io/jasonz-li/wow-ah-tracker   <-- built + tested by GitHub Actions
           |
   Blizzard API  <-- the app calls it every 15 min (outbound)
```

---

## The AWS ideas, in plain words

| Thing | Like... | What it is here |
|---|---|---|
| **Region** | Which city your computers live in | Where everything is created, e.g. `us-east-1` (N. Virginia). Keep everything in ONE region. |
| **EC2** | Renting a computer in a data center | The server that runs our two Docker containers (app + Redis). |
| **AMI** | The operating system installed on that computer | Ubuntu 24.04. |
| **Instance type** | The computer's size | `t3.micro`: 2 small CPUs, 1 GB memory. Small, cheap, free-tier eligible. |
| **Key pair** | The only key to the server's front door | A `.pem` file you download once and use to log in with SSH. |
| **Security group** | A bouncer with a guest list | A firewall: which ports are open, and to whom. |
| **RDS** | Renting a database with a caretaker | Postgres run by AWS: they handle backups, updates and the disk. |
| **VPC** | The private road network between your AWS things | The server and database talk privately; the database has no internet access at all. |
| **Budget alert** | A text from your bank | An email if spending passes $1, so a mistake never becomes a surprise bill. |

**How to say it in an interview:** "The app runs as Docker containers on an EC2
instance, the database is RDS Postgres in a private subnet that only the app's
security group can reach, and CI publishes the image to GitHub Container Registry,
so deploying is just pulling the new image."

---

## Before you start: money

New AWS accounts are on the **Free plan**: about $100 to $200 in credits, for
**6 months**. After that the account is closed unless you upgrade to a paid plan,
and roughly this setup then costs about **$25/month** (server ~$8, database ~$14,
public IP ~$4). To keep costs at $0, stop or delete everything (see
[Turning it off](#turning-it-off)) when you are done showing it.

Rules that keep it free:
- Only pick options labeled **Free tier eligible**.
- Turn **off** RDS storage autoscaling, Multi-AZ, Performance Insights and Enhanced monitoring.
- Set up the budget alert below first.

---

## Step 1. Create the account and a budget alert

1. Sign up at <https://aws.amazon.com/free> (needs a card and phone number).
2. In the console's top-right corner, pick the region **US East (N. Virginia) us-east-1**. Use it for every step.
3. Search **Budgets**, then **Create budget**, then **Use a template**, then **Zero spend budget**. Enter your email and create it.

## Step 2. Two security groups (the bouncers)

Console, then **EC2**, then **Security Groups**, then **Create security group**. Make two:

**`ahtracker-app-sg`** (for the server)

| Type | Port | Source | Why |
|---|---|---|---|
| SSH | 22 | **My IP** | Only you can log in. |
| Custom TCP | 8080 | Anywhere-IPv4 (`0.0.0.0/0`) | The API. Prices are public data and the app only exposes read endpoints plus `/actuator/health`. |

**`ahtracker-db-sg`** (for the database)

| Type | Port | Source | Why |
|---|---|---|---|
| PostgreSQL | 5432 | Custom: pick **`ahtracker-app-sg`** | ONLY our server may talk to the database: not you, not the internet. |

Picking a security group as the source (instead of an IP) means "anything wearing
that badge", so it keeps working if the server's IP changes.

## Step 3. The database (RDS)

Console, then **RDS**, then **Create database**:

| Setting | Value |
|---|---|
| Creation method | **Standard create** |
| Engine | **PostgreSQL**, version **16.x** (same major as local) |
| Template | **Free tier** |
| DB instance identifier | `ahtracker-db` |
| Master username | `ahtracker` |
| Credentials | **Self managed**, type a strong password and save it in your password manager |
| Instance class | `db.t4g.micro` or `db.t3.micro` (whichever shows Free tier) |
| Storage | 20 GB, gp2/gp3, **untick "Enable storage autoscaling"** |
| Connectivity, Compute resource | **Don't connect to an EC2 compute resource** |
| Public access | **No** |
| VPC security group | Choose existing: **`ahtracker-db-sg`** (remove `default`) |
| Monitoring | Turn off Performance Insights and Enhanced monitoring |
| Additional configuration, Initial database name | **`ahtracker`** (easy to miss: without it there is no database to connect to) |
| Backup retention | 1 day |

Create it (takes about 10 minutes). Then open it and copy the **Endpoint**, e.g.
`ahtracker-db.abc123xyz.us-east-1.rds.amazonaws.com`.

You don't create any tables: **Flyway** creates them on the app's first start.

## Step 4. The server (EC2)

Console, then **EC2**, then **Launch instance**:

| Setting | Value |
|---|---|
| Name | `ahtracker` |
| AMI | **Ubuntu Server 24.04 LTS** (64-bit **x86**, not Arm: the CI image is x86) |
| Instance type | **t3.micro** (or t2.micro, whichever shows Free tier eligible) |
| Key pair | **Create new key pair**: `ahtracker-key`, RSA, `.pem`. Save it to e.g. `C:\Users\<you>\.ssh\` |
| Network settings, Firewall | **Select existing security group**: `ahtracker-app-sg` |
| Storage | 20 GiB gp3 |

Launch, open the instance, and copy its **Public IPv4 address**.

## Step 5. Log in with SSH (from PowerShell)

Windows refuses to use a key file other users can read, so lock it to your user first:

```powershell
icacls "$env:USERPROFILE\.ssh\ahtracker-key.pem" /inheritance:r /grant:r "$($env:USERNAME):(R)"
```

```powershell
ssh -i "$env:USERPROFILE\.ssh\ahtracker-key.pem" ubuntu@YOUR-EC2-PUBLIC-IP
```

Type `yes` the first time. You are now typing on the AWS server.

## Step 6. Install Docker on the server (once)

```bash
git clone https://github.com/jasonz-li/wow-ah-tracker.git
cd wow-ah-tracker
sudo bash deploy/ec2-setup.sh
exit
```

The script installs Docker and adds 2 GB of swap. Then log in again (Step 5) so
your user can run `docker` without `sudo`.

## Step 7. Secrets: the `.env` file (on the server)

```bash
cd ~/wow-ah-tracker
cp .env.production.example .env
nano .env
```

Fill in your Blizzard client id/secret, the RDS endpoint (in `DB_URL`) and the
RDS password. Save with `Ctrl+O`, `Enter`, `Ctrl+X`. The deploy script makes the
file readable by your user only (`chmod 600`). It never goes into git or into the
Docker image.

## Step 8. Start it

```bash
./deploy/deploy.sh
```

It downloads the image CI built, starts the app and Redis, and waits for the
health check. Then, from your PC:

- `http://YOUR-EC2-PUBLIC-IP:8080/actuator/health` shows `{"status":"UP"}`
- after about a minute, `http://YOUR-EC2-PUBLIC-IP:8080/houses` lists the 3 auction houses
- `http://YOUR-EC2-PUBLIC-IP:8080/prices/export?house=113` returns the Horde prices

Useful commands on the server:

```bash
docker compose -f docker-compose.prod.yml logs -f app   # live logs (Ctrl+C to leave)
docker compose -f docker-compose.prod.yml ps            # is it running?
free -h                                                 # memory + swap use
```

## Updating to a new version

Push to `main`. GitHub Actions runs the tests and publishes a new image. Then on the server:

```bash
cd ~/wow-ah-tracker && git pull && ./deploy/deploy.sh
```

---

## If something goes wrong

| Symptom | Likely cause |
|---|---|
| `ssh` times out | Security group port 22 isn't "My IP" any more (your home IP changed): edit the rule. |
| `ssh`: "UNPROTECTED PRIVATE KEY FILE" | Run the `icacls` command from Step 5. |
| Logs: `Connection to ...rds.amazonaws.com refused/timed out` | `ahtracker-db-sg` doesn't allow 5432 from `ahtracker-app-sg`, or the endpoint in `DB_URL` is wrong. |
| Logs: `database "ahtracker" does not exist` | The "Initial database name" was left empty in Step 3 (RDS console, Configuration tab, shows DB name `-`). Easiest fix: use the built-in database, i.e. end `DB_URL` with `:5432/postgres?...`. Flyway creates the tables there. |
| The new database says "Aurora PostgreSQL" / serverless, or uses IAM login | The console's quick "express" setup was used. Delete it and create again with **Standard/Full configuration**, engine **PostgreSQL** (not Aurora), password authentication. |
| `ssh` and port 8080 both time out | The server's security group has the wrong rules, e.g. the database rule ended up in `ahtracker-app-sg`. It must have SSH (My IP) and 8080 (Anywhere); the PostgreSQL rule belongs in `ahtracker-db-sg`. Also check both groups exist in the **same region** as the server. |
| Logs: `password authentication failed` | `DB_PASSWORD` in `.env` doesn't match the RDS master password. |
| Logs: `Field clientId ... must not be blank` | Blizzard values missing in `.env`. |
| `deploy.sh`: `denied` when pulling the image | The ghcr.io package is private: on GitHub, open the package's settings and set visibility to Public. |
| Page doesn't load from your PC | Port 8080 isn't open in `ahtracker-app-sg`. |

## Turning it off

- **Pause** (keeps data; stopped servers cost little, but the database's disk is still billed and a stopped RDS automatically restarts after 7 days): EC2, Instance state, **Stop**; RDS, Actions, **Stop temporarily**.
- **Delete everything** (costs drop to $0): EC2, **Terminate** the instance; RDS, **Delete** the database (untick final snapshot if you don't need the data); then delete the two security groups and release any Elastic IP.

---

## Design notes (for the README / interviews)

- **Why RDS instead of Postgres in a container on the same server?** Managed
  backups, patching and a disk that survives the server. The trade-off is cost
  after the free plan; Postgres-in-Docker on the EC2 box would be the budget option.
- **Why build the image in CI instead of on the server?** A 1 GB server can run
  out of memory compiling Java, and the image that runs in production is exactly
  the one whose tests passed.
- **Why no HTTPS yet?** The API serves public price data and has no logins. Next
  steps would be a domain and a reverse proxy such as Caddy (free Let's Encrypt certificates).
- **Memory budget:** app capped at 700 MB (heap ~525 MB; a full 3-house ingest
  peaks around 400 MB), Redis 100 MB, plus 2 GB swap as a safety net.
- **Disk budget:** ~11 MB per hour of prices (3 houses). A nightly retention job
  keeps 35 days (~9 GB), under the 20 GB RDS free tier.
