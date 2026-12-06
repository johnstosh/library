# library production on Oracle Cloud (OCI)

Since 2026-12-04 production library runs on the same Ampere A1 VM as wiki and freight
(VM.Standard.A1.Flex, Ubuntu arm64) at https://library.muczynskifamily.com, deployed from `main`.
Commits go to `main` only. There is no `dev` branch.
https://library-dev.muczynskifamily.com is an alias to the same app. The old Google Cloud Run
services (library, library-dev) are stopped (ingress internal), not deleted. Cloud SQL was not deleted.

- `oci/Dockerfile.oci`: multi-stage arm64 build (frontend + jar + JRE).
- `oci/docker-compose.yml`: the app on 127.0.0.1:8083. Postgres is the shared container from `oci-work` (`postgres`, network `oci-pg`, volume `library_library-pg`), not a service in this file.
- `oci/nginx-library.muczynskifamily.com.conf`: nginx vhost for both hostnames (HTTP to HTTPS, wildcard cert, proxy to 8083). The same file is copied in the private `oci-work` repo under `nginx/`.
- `oci/deploy-oci.sh`: on the VM, fetch `main` and rebuild/restart the containers.
- Weekly redeploy: Wednesdays 3:30 AM America/New_York, `/opt/oci-work/weekly-redeploy.sh` from the private `oci-work` repo (`vm/weekly-redeploy.sh`). It fetches `main`, rebuilds, health-checks, and rolls back to the previous image on failure. Log: `/var/log/oci-redeploy/redeploy.log`. Library is healthy when `http://127.0.0.1:8083/api/books/count` and `https://library.muczynskifamily.com/` both return 200.

The database is the shared Postgres 15 container on the VM (`jdbc:postgresql://postgres:5432/library`), not Cloud SQL and not OCI MySQL. Bed-and-breakfast and scrabble use other databases in that same container. A weekly rebuild recreates the app container and does not restart Postgres. `APP_EXTERNAL_BASE_URL` is `https://library.muczynskifamily.com`.

Do not move this catalog with `pg_dump` and `pg_restore`. The photos are large objects, and a dump takes hours. Export the JSON and the images from Data Management, then restore them that way. The 2026-12-04 copy used a dump because that work had already started. The `book` table had 4080 rows and `GET /api/books/count` returned 3693.

Secrets live only in `oci/.env` on the VM (git-ignored; template `oci/env.example`): the local Postgres password, `MAIL_FROM_ADDRESS`, `MAIL_SMTP_USERNAME`, and `GMAIL_TOKEN_FOR_SEND`. Containers restart on boot (`restart: unless-stopped`).

## Checkout on the VM

`/opt/apps/library` is owned by `ubuntu` and deploys from `main` only. There is no `dev` branch. The remote is public HTTPS `https://github.com/johnstosh/library.git`, and the fetch refspec is `main` only. There is no deploy key. Run git in this directory as `ubuntu`. A root git command leaves `.git` root-owned and the Wednesday fetch fails.

Run `./gradlew test` in this repo before pushing. Nginx proxies `library.muczynskifamily.com` and `library-dev.muczynskifamily.com` to `127.0.0.1:8083`. The weekly job's health check is `http://127.0.0.1:8083/api/books/count` and `https://library.muczynskifamily.com/`. The machine layout, cron, and SSH are in the private `oci-work` repo (`README.md`, `repos.md`, `cron.md`, `ssh.md`). Rebuild this app with:

```bash
sudo -u ubuntu /opt/oci-work/weekly-redeploy.sh --force library
```
