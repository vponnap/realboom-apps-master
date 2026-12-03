# Jenkins server: nginx and HTTPS certificates

Commands for the Ubuntu Jenkins host (EC2) to install nginx, publish the realboom sites by domain name and get free Let's Encrypt certificates. The site definitions are in [nginx-realboom.conf](nginx-realboom.conf); the background is in [runbook.md](runbook.md) section 5.

Site files in this folder: [nginx-realboom.conf](nginx-realboom.conf) (the `realboom.thebridaldesire.com` subdomains), [nginx-pasupukumkuma.conf](nginx-pasupukumkuma.conf) (customer site, section 9) and [nginx-ops-pasupukumkuma.conf](nginx-ops-pasupukumkuma.conf) (staff site, section 10). Section 11 has the same two sites as commands to paste straight on the server.

Run everything as the `ubuntu` user with `sudo`. Replace `<SERVER_PUBLIC_IP>` with the instance's public (Elastic) IP.

## 1. Before you start

1. **Elastic IP.** Attach an Elastic IP to the instance, otherwise the public IP changes on a stop/start and DNS breaks.
2. **DNS.** Create A records pointing at `<SERVER_PUBLIC_IP>` for every name below (or one wildcard `*.realboom` record):

   | Name | Purpose |
   |---|---|
   | `realboom.thebridaldesire.com` | Web and the platform API |
   | `admin.realboom.thebridaldesire.com` | AdminWeb |
   | `customer.realboom.thebridaldesire.com` | CustomerApp |
   | `driver.realboom.thebridaldesire.com` | DriverApp |
   | `wallet.realboom.thebridaldesire.com` | WalletWeb |
   | `matrimony.realboom.thebridaldesire.com` | MatrimonyCustomer |
   | `matrimony-ops.realboom.thebridaldesire.com` | MatrimonyWeb (ops portal) |
   | `jenkins.realboom.thebridaldesire.com` | Jenkins (optional, section 6) |

3. **Security group.** Open inbound **80** and **443** to the world. Keep **22** limited to your IP. Once nginx fronts the apps, close the public app ports (8101-8105, 9101, 105, 106) and Jenkins 8080.
4. **Check DNS has propagated** before asking for certificates, or Let's Encrypt fails:

   ```bash
   dig +short realboom.thebridaldesire.com
   dig +short admin.realboom.thebridaldesire.com
   # each must print <SERVER_PUBLIC_IP>
   ```

## 2. Install nginx

```bash
sudo apt update
sudo apt install -y nginx
sudo systemctl enable --now nginx
systemctl status nginx --no-pager
nginx -v
```

If `ufw` is active, allow web traffic (skip when the security group is the only firewall):

```bash
sudo ufw status
sudo ufw allow 'Nginx Full'
```

Check from your PC: `http://<SERVER_PUBLIC_IP>` shows the "Welcome to nginx" page.

## 3. Install the realboom site

Get `nginx-realboom.conf` onto the server (clone the repo, or copy the file with `scp`). The Jenkins workspace of any pipeline that checks out `Devops` also works. Then:

```bash
sudo cp nginx-realboom.conf /etc/nginx/sites-available/realboom
sudo ln -sf /etc/nginx/sites-available/realboom /etc/nginx/sites-enabled/realboom
sudo rm -f /etc/nginx/sites-enabled/default      # the stock welcome page would otherwise answer unknown names
sudo nginx -t && sudo systemctl reload nginx
```

If `nginx -t` reports a duplicate `$connection_upgrade`, another site file already defines it: delete the `map` block at the top of `nginx-realboom.conf` and copy it again.

Quick check, with the apps running on their host ports:

```bash
curl -I -H "Host: realboom.thebridaldesire.com" http://127.0.0.1/
```

## 4. Install certbot

```bash
sudo apt install -y certbot python3-certbot-nginx
certbot --version
```

If the apt package is not available on your Ubuntu release, use the snap instead:

```bash
sudo snap install --classic certbot
sudo ln -sf /snap/bin/certbot /usr/bin/certbot
```

## 5. Get the certificates

Once every name resolves to this server and port 80 is open:

```bash
sudo certbot --nginx \
  -d realboom.thebridaldesire.com \
  -d admin.realboom.thebridaldesire.com \
  -d customer.realboom.thebridaldesire.com \
  -d driver.realboom.thebridaldesire.com \
  -d wallet.realboom.thebridaldesire.com \
  -d matrimony.realboom.thebridaldesire.com \
  -d matrimony-ops.realboom.thebridaldesire.com \
  -m <YOUR_EMAIL> --agree-tos --no-eff-email --redirect
```

- `--nginx` edits the matching `server_name` blocks to add HTTPS. Each `-d` name must appear as a `server_name` in the config.
- `--redirect` sends plain HTTP to HTTPS.
- Test with `--dry-run` first to avoid Let's Encrypt rate limits while you are still fixing DNS: add `--dry-run` to the command above, then run it again without it.

Check the result:

```bash
sudo certbot certificates
curl -I https://realboom.thebridaldesire.com
sudo nginx -t && sudo systemctl reload nginx
```

### One wildcard certificate instead (optional)

A wildcard `*.realboom.thebridaldesire.com` needs a DNS challenge, so it works only if your DNS provider has a certbot plugin (for example Route 53):

```bash
sudo apt install -y python3-certbot-dns-route53
sudo certbot certonly --dns-route53 -d realboom.thebridaldesire.com -d '*.realboom.thebridaldesire.com' \
  -m <YOUR_EMAIL> --agree-tos --no-eff-email
```

The server then needs an IAM role that may change that hosted zone's records. You then point `ssl_certificate` at `/etc/letsencrypt/live/realboom.thebridaldesire.com/fullchain.pem` yourself.

## 6. Put Jenkins behind nginx and HTTPS (optional)

Add a site for `jenkins.realboom.thebridaldesire.com`:

```bash
sudo tee /etc/nginx/sites-available/jenkins > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name jenkins.realboom.thebridaldesire.com;

    client_max_body_size 100m;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header X-Forwarded-Port $server_port;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_read_timeout 90s;
        proxy_request_buffering off;
    }
}
EOF
sudo ln -sf /etc/nginx/sites-available/jenkins /etc/nginx/sites-enabled/jenkins
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d jenkins.realboom.thebridaldesire.com -m <YOUR_EMAIL> --agree-tos --no-eff-email --redirect
```

Then, in Jenkins: **Manage Jenkins -> System -> Jenkins URL** set to `https://jenkins.realboom.thebridaldesire.com/`. To stop Jenkins answering on its raw port, make it listen only on localhost: `sudo systemctl edit jenkins` and add

```
[Service]
Environment="JENKINS_LISTEN_ADDRESS=127.0.0.1"
```

then `sudo systemctl restart jenkins` (and close port 8080 in the security group).

## 7. Renewal

Certificates last 90 days. The certbot package installs a systemd timer that renews them twice a day:

```bash
systemctl list-timers | grep certbot
sudo certbot renew --dry-run
```

Nothing else is needed. If a renewal ever fails, `sudo journalctl -u certbot --since "7 days ago"` shows why.

## 8. Troubleshooting

| Symptom | Check |
|---|---|
| certbot: "Timeout during connect" / "Connection refused" | Port 80 closed in the security group, or DNS does not point at this server (`dig +short <name>`). |
| certbot: "Could not find a matching server block" | The name is missing from a `server_name` in the nginx site, or the site is not enabled (`ls /etc/nginx/sites-enabled`). |
| `nginx -t` fails after certbot | Run `sudo nginx -t` and read the file and line it names. |
| 502 Bad Gateway | The app container is not running on its host port: `docker ps` and `curl -I http://127.0.0.1:<port>`. |
| Too many certificates (rate limit) | Use `--dry-run` while testing; the limit is 5 duplicate certificates per week. |
| Browser warns about the certificate | Open it in the browser: the name on it must match the address you typed. |
| `nginx -t`: "cannot load certificate ... No such file or directory" | The full site file was installed before the certificate exists. Put the temporary HTTP-only site back (section 11, step 1), get the certificate, then install the full file again. nginx keeps running on its old configuration until a reload succeeds, so do not restart it in this state. |
| `certbot: command not found` | certbot is not installed: section 4 (`sudo apt install -y certbot`, or the snap). |
| `curl` to `https://...` says "Failed to connect ... port 443" | Nothing listens on 443 yet (only the temporary HTTP site is installed), or the security group does not allow inbound 443. |
| "This site can't be reached" for `ops-pasupukumkuma.net` | A typo: the staff site is `ops.pasupukumkuma.net` (a dot, not a hyphen). |
| `http2 on;` rejected by `nginx -t` | nginx is older than 1.25.1: delete the line and write `listen 443 ssl http2;` (and `listen [::]:443 ssl http2;`). |
| The page shows only the word "ok" | The temporary site is still installed: install the full site file. |

Useful commands: `sudo nginx -t`, `sudo systemctl reload nginx`, `sudo tail -f /var/log/nginx/error.log`, `sudo certbot certificates`.

## 9. Another domain: pasupukumkuma.net (matrimony customer site)

The site file is [nginx-pasupukumkuma.conf](nginx-pasupukumkuma.conf), laid out like `nginx-pasupukunkuma.conf`: an HTTP block that keeps the certbot challenge path open and redirects everything else, and an HTTPS block for the customer web app (host port 106) with `/api/` going to the ApiGateway (9101). It needs no snippet files.

The HTTPS block reads the certificate files, and nginx will not load it until they exist. So the order is: temporary HTTP site, then certificate, then the full file.

1. **DNS** (where `pasupukumkuma.net` is managed): add two A records to the server's public IP and wait until they resolve:

| Type | Name | Value |
|---|---|---|
| A | `@` (pasupukumkuma.net) | `<SERVER_PUBLIC_IP>` |
| A | `www` | `<SERVER_PUBLIC_IP>` |

```bash
dig +short pasupukumkuma.net
dig +short www.pasupukumkuma.net
# both must print <SERVER_PUBLIC_IP>
```

2. **Temporary HTTP-only site** (nginx and certbot from sections 2 and 4 must be installed):

```bash
sudo mkdir -p /var/www/html
sudo tee /etc/nginx/sites-available/pasupukumkuma > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name pasupukumkuma.net www.pasupukumkuma.net;
    location /.well-known/acme-challenge/ { root /var/www/html; }
    location / { return 200 "ok"; }
}
EOF
sudo ln -sf /etc/nginx/sites-available/pasupukumkuma /etc/nginx/sites-enabled/pasupukumkuma
sudo nginx -t && sudo systemctl reload nginx
```

3. **Get the certificate** (test with `--dry-run` first, then run it without):

```bash
sudo certbot certonly --webroot -w /var/www/html      -d pasupukumkuma.net -d www.pasupukumkuma.net      -m <YOUR_EMAIL> --agree-tos --no-eff-email --dry-run
sudo certbot certonly --webroot -w /var/www/html      -d pasupukumkuma.net -d www.pasupukumkuma.net      -m <YOUR_EMAIL> --agree-tos --no-eff-email
ls /etc/letsencrypt/live/pasupukumkuma.net/
```

The certificate is stored under the first `-d` name: `/etc/letsencrypt/live/pasupukumkuma.net/`.

4. **Install the full site file** (it replaces the temporary one):

```bash
sudo cp nginx-pasupukumkuma.conf /etc/nginx/sites-available/pasupukumkuma
sudo nginx -t && sudo systemctl reload nginx
```

If `nginx -t` complains about `http2 on;`, your nginx is older than 1.25.1: delete that line and change both `listen ... ssl;` lines to `listen 443 ssl http2;` and `listen [::]:443 ssl;`.

5. **Check:**

```bash
sudo certbot certificates
curl -I http://pasupukumkuma.net        # 301 to https
curl -I https://pasupukumkuma.net
curl -I https://www.pasupukumkuma.net
```

Renewal is automatic (section 7) and uses the same webroot, so keep the `/.well-known/acme-challenge/` block in the file.

6. **Redeploy** so the services accept the new origin: ApiGateway (`CORS_ORIGINS`) and MatrimonyAPIService (`CORS_ALLOWED_ORIGIN_PATTERNS`) list `https://pasupukumkuma.net` and `https://www.pasupukumkuma.net`. If the MatrimonyCustomer app was built with another site's address as its API URL, rebuild and redeploy it as well.


## 10. The staff portal: ops.pasupukumkuma.net

The site file is [nginx-ops-pasupukumkuma.conf](nginx-ops-pasupukumkuma.conf). It is separate from the customer site of section 9, so each can be installed or changed on its own. It serves the staff portal (Web, host port 8101), the micro-frontend remotes the portal loads under the same address (`/admin-remote/` to AdminWeb 8102, `/matrimony-remote/` to MatrimonyWeb 105, `/wallet-remote/` to WalletWeb 8105) and sends `/api/` to the ApiGateway (9101), WebSocket upgrade included. The order is the same as in section 9: temporary HTTP site, then certificate, then the full file.

1. **DNS:** add one A record, `ops` (ops.pasupukumkuma.net), to the server's public IP and wait until it resolves:

```bash
dig +short ops.pasupukumkuma.net
# must print <SERVER_PUBLIC_IP>
```

2. **Temporary HTTP-only site:**

```bash
sudo mkdir -p /var/www/html
sudo tee /etc/nginx/sites-available/ops-pasupukumkuma > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name ops.pasupukumkuma.net;
    location /.well-known/acme-challenge/ { root /var/www/html; }
    location / { return 200 "ok"; }
}
EOF
sudo ln -sf /etc/nginx/sites-available/ops-pasupukumkuma /etc/nginx/sites-enabled/ops-pasupukumkuma
sudo nginx -t && sudo systemctl reload nginx
```

3. **Get the certificate** (test with `--dry-run` first, then without):

```bash
sudo certbot certonly --webroot -w /var/www/html -d ops.pasupukumkuma.net -m <YOUR_EMAIL> --agree-tos --no-eff-email --dry-run
sudo certbot certonly --webroot -w /var/www/html -d ops.pasupukumkuma.net -m <YOUR_EMAIL> --agree-tos --no-eff-email
ls /etc/letsencrypt/live/ops.pasupukumkuma.net/
```

4. **Install the full site file** (it replaces the temporary one):

```bash
sudo cp nginx-ops-pasupukumkuma.conf /etc/nginx/sites-available/ops-pasupukumkuma
sudo nginx -t && sudo systemctl reload nginx
```

If `nginx -t` complains about `http2 on;`, see the note in section 9.

5. **Check:**

```bash
curl -I http://ops.pasupukumkuma.net                                  # 301 to https
curl -I https://ops.pasupukumkuma.net
curl -I https://ops.pasupukumkuma.net/admin-remote/remoteEntry.json   # 200
curl -I https://ops.pasupukumkuma.net/matrimony-remote/remoteEntry.json
curl -I https://ops.pasupukumkuma.net/wallet-remote/remoteEntry.json
```

6. **Redeploy** the ApiGateway (`CORS_ORIGINS` must list `https://ops.pasupukumkuma.net`) and rebuild the staff portal and the remotes with the `realboom` configuration, whose API and remote addresses point to this site. The reports remote is in the portal's manifest but has no job or port yet; add its `location` (a comment in the site file shows how) when it is deployed.


## 11. Writing the two sites straight on the server (no repository copy)

The site files for the two pasupukumkuma domains can be written on the server with the commands below, so nothing has to be copied from the repository: [nginx-pasupukumkuma.conf](nginx-pasupukumkuma.conf) (customer site) and [nginx-ops-pasupukumkuma.conf](nginx-ops-pasupukumkuma.conf) (staff site). The repository files stay the reference; keep both in step.

Rules that avoid the usual failures:

- **Order matters:** temporary HTTP site, certificate, full file. The full file names the certificate files, and `nginx -t` fails while they do not exist.
- **One certificate per site**, stored under the first `-d` name: `/etc/letsencrypt/live/pasupukumkuma.net/` (covers `www` too) and `/etc/letsencrypt/live/ops.pasupukumkuma.net/`.
- Both sites keep `/.well-known/acme-challenge/` open on port 80: certbot's automatic renewal (section 7) uses it.
- The security group must allow inbound **80 and 443**. Check from your own PC, not only from the server.
- Before replacing a working file, keep a copy: `sudo cp /etc/nginx/sites-available/<name> /tmp/<name>.bak`.
- nginx is only reloaded when `nginx -t` succeeds (`sudo nginx -t && sudo systemctl reload nginx`), so a bad file never takes the running sites down.

### 11.1 Customer site: pasupukumkuma.net and www

Host ports: MatrimonyCustomer 106, ApiGateway 9101.

```bash
# 1. Temporary HTTP-only site (lets certbot verify the domain)
sudo mkdir -p /var/www/html
sudo tee /etc/nginx/sites-available/pasupukumkuma > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name pasupukumkuma.net www.pasupukumkuma.net;
    location /.well-known/acme-challenge/ { root /var/www/html; }
    location / { return 200 "ok"; }
}
EOF
sudo ln -sf /etc/nginx/sites-available/pasupukumkuma /etc/nginx/sites-enabled/pasupukumkuma
sudo nginx -t && sudo systemctl reload nginx
curl -s http://pasupukumkuma.net          # must print: ok

# 2. Certificate (one for both names; --dry-run first)
sudo certbot certonly --webroot -w /var/www/html -d pasupukumkuma.net -d www.pasupukumkuma.net -m <YOUR_EMAIL> --agree-tos --no-eff-email --dry-run
sudo certbot certonly --webroot -w /var/www/html -d pasupukumkuma.net -d www.pasupukumkuma.net -m <YOUR_EMAIL> --agree-tos --no-eff-email
ls /etc/letsencrypt/live/pasupukumkuma.net/      # fullchain.pem and privkey.pem

# 3. Full site file (only after step 2 worked)
sudo tee /etc/nginx/sites-available/pasupukumkuma > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name pasupukumkuma.net www.pasupukumkuma.net;
    location /.well-known/acme-challenge/ { root /var/www/html; }
    location / { return 301 https://$host$request_uri; }
}

server {
    listen 443 ssl;
    listen [::]:443 ssl;
    http2 on;
    server_name pasupukumkuma.net www.pasupukumkuma.net;

    ssl_certificate     /etc/letsencrypt/live/pasupukumkuma.net/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/pasupukumkuma.net/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_prefer_server_ciphers off;
    ssl_session_cache shared:SSL:10m;
    ssl_session_timeout 1d;
    ssl_session_tickets off;

    client_max_body_size 12m;

    location / {
        proxy_pass http://127.0.0.1:106;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /api/ {
        proxy_pass http://127.0.0.1:9101;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_read_timeout 86400;
    }
}
EOF
sudo nginx -t && sudo systemctl reload nginx

# 4. Check
curl -I http://pasupukumkuma.net          # 301 to https
curl -I https://pasupukumkuma.net         # 200
curl -I https://www.pasupukumkuma.net     # 200
```

### 11.2 Staff site: ops.pasupukumkuma.net

Host ports: Web 8101, AdminWeb remote 8102, MatrimonyWeb remote 105, WalletWeb remote 8105, ApiGateway 9101.

```bash
# 1. Temporary HTTP-only site
sudo mkdir -p /var/www/html
sudo tee /etc/nginx/sites-available/ops-pasupukumkuma > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name ops.pasupukumkuma.net;
    location /.well-known/acme-challenge/ { root /var/www/html; }
    location / { return 200 "ok"; }
}
EOF
sudo ln -sf /etc/nginx/sites-available/ops-pasupukumkuma /etc/nginx/sites-enabled/ops-pasupukumkuma
sudo nginx -t && sudo systemctl reload nginx
curl -s http://ops.pasupukumkuma.net      # must print: ok

# 2. Certificate
sudo certbot certonly --webroot -w /var/www/html -d ops.pasupukumkuma.net -m <YOUR_EMAIL> --agree-tos --no-eff-email --dry-run
sudo certbot certonly --webroot -w /var/www/html -d ops.pasupukumkuma.net -m <YOUR_EMAIL> --agree-tos --no-eff-email
ls /etc/letsencrypt/live/ops.pasupukumkuma.net/

# 3. Full site file (only after step 2 worked)
sudo tee /etc/nginx/sites-available/ops-pasupukumkuma > /dev/null <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name ops.pasupukumkuma.net;
    location /.well-known/acme-challenge/ { root /var/www/html; }
    location / { return 301 https://$host$request_uri; }
}

server {
    listen 443 ssl;
    listen [::]:443 ssl;
    http2 on;
    server_name ops.pasupukumkuma.net;

    ssl_certificate     /etc/letsencrypt/live/ops.pasupukumkuma.net/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/ops.pasupukumkuma.net/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    ssl_prefer_server_ciphers off;
    ssl_session_cache shared:SSL:10m;
    ssl_session_timeout 1d;
    ssl_session_tickets off;

    client_max_body_size 20m;

    location / {
        proxy_pass http://127.0.0.1:8101;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /admin-remote/ {
        proxy_pass http://127.0.0.1:8102/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
    }

    location /matrimony-remote/ {
        proxy_pass http://127.0.0.1:105/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
    }

    location /wallet-remote/ {
        proxy_pass http://127.0.0.1:8105/;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
    }

    location /api/ {
        proxy_pass http://127.0.0.1:9101;
        proxy_http_version 1.1;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_connect_timeout 5s;
        proxy_send_timeout 300s;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_read_timeout 86400;
    }
}
EOF
sudo nginx -t && sudo systemctl reload nginx

# 4. Check
curl -I http://ops.pasupukumkuma.net                                  # 301 to https
curl -I https://ops.pasupukumkuma.net                                 # 200
curl -I https://ops.pasupukumkuma.net/admin-remote/remoteEntry.json   # 200
curl -I https://ops.pasupukumkuma.net/matrimony-remote/remoteEntry.json
curl -I https://ops.pasupukumkuma.net/wallet-remote/remoteEntry.json
```

### 11.3 Afterwards

- **Renewal** is automatic (section 7). Test it once: `sudo certbot renew --dry-run`.
- **Gateway origins:** the ApiGateway job must list `https://pasupukumkuma.net`, `https://www.pasupukumkuma.net` and `https://ops.pasupukumkuma.net` in `CORS_ORIGINS`.
- **Monitoring:** the Observability probe watches `https://pasupukumkuma.net` and `https://ops.pasupukumkuma.net` (SiteDown and the certificate-expiry alerts).
- **Undo a site:** `sudo rm /etc/nginx/sites-enabled/<name> && sudo nginx -t && sudo systemctl reload nginx` (the certificate stays; `sudo certbot delete --cert-name <name>` removes it).
- **Log files for the Edge Traffic dashboard:** these two site files do not write the JSON access log that `nginx-realboom.conf` defines (they are self-contained). Add `access_log /var/log/nginx/realboom-access.log realboom_json;` to a server block only when the `realboom_json` log format is defined in the same nginx (it comes from `nginx-realboom.conf`), otherwise `nginx -t` fails.
