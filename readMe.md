# Home Page API

> Backend API for my personal dashboard ecosystem (Home Page, Cleaning Schedule, Flash Cards, Utilities, and more) <br/>
> [Live - Home Page API](https://home-page-api.ryan-brock.com/)

---

## Table of Contents

- [What's My Purpose?](#whats-my-purpose)
- [How to Use](#how-to-use)
- [Technologies](#technologies)
- [Getting Started (Local Setup)](#getting-started-local-setup)
  - [Run Locally](#run-locally)
  - [Test](#test)
  - [GitHub Actions](#github-actions)
  - [Build](#build)
  - [Deploy](#deploy)
- [How to Contribute](#how-to-contribute)

---

## What's My Purpose?

This is a Kotlin + Spring Boot backend API that powers multiple frontend projects by aggregating data from web sources and local repositories, then exposing that data through REST endpoints.

Primary features include:

- Cleaning schedule CRUD (H2-backed, API key protected on write operations)
- Sports and event scraping (MMA, ESPN, GDQ, auction data)
- Home media search + sync from remote source files
- Flash card and spot price data endpoints
- Pending recipe submission endpoints (API key protected), which trigger a GitHub `repository_dispatch` to [family-recipes](https://github.com/rbrock44/family-recipes) to kick off recipe processing

---

## How to Use

Run the API, then call endpoints from your frontend or via cURL/Postman.

Interactive docs (Swagger UI), generated from the controllers so they never drift:

- Local: http://localhost:8090/swagger-ui.html
- Live: https://home-page-api.ryan-brock.com/swagger-ui.html
- Raw OpenAPI JSON: `/v3/api-docs`

Routes protected by `X-API-Key` show a lock; use **Authorize** to send the key.

Common route groups:

- `/cleaning-schedule`
  - `GET /cleaning-schedule/week?startDate=YYYY-MM-DD`
  - `GET /cleaning-schedule`
  - `POST /cleaning-schedule/add` (requires `X-API-Key` header)
  - `POST /cleaning-schedule/edit` (requires `X-API-Key` header)
  - `DELETE /cleaning-schedule?id={id}` (requires `X-API-Key` header)
- `/games-per-date`
  - `GET /games-per-date/basketball/upcoming`
  - `GET /games-per-date/basketball/next?day=yyyyMMdd`
  - `GET /games-per-date/basketball/previous?day=yyyyMMdd`
  - `GET /games-per-date/football/upcoming`
  - `GET /games-per-date/football/next?day=yyyyMMdd`
  - `GET /games-per-date/football/previous?day=yyyyMMdd`
- `/fight-card`
  - `GET /fight-card/upcoming`
  - `GET /fight-card/all`
- `/gdq`
  - `GET /gdq/upcoming`
- `/auction`
  - `GET /auction/today`
  - `GET /auction/upcoming`
- `/home-media-search`
  - `GET /home-media-search?criteria=...`
- `/media`
  - `GET /media/update`
- `/flash-cards`
  - `GET /flash-cards`
- `/spot-price`
  - `GET /spot-price`
- `/recipe/pending` (all routes require the `X-API-Key` header)
  - `POST /recipe/pending` - submit a recipe for review (submit key, `RECIPE_SUBMIT_API_KEY`)
  - `GET /recipe/pending?status=PENDING|APPROVED` - list recipes, optionally by status (admin key, `API_KEY`)
  - `GET /recipe/pending/count` - how many are waiting for review (admin key)
  - `POST /recipe/pending/{id}/approve` - mark a recipe ready to publish and wake family-recipes (admin key)
  - `DELETE /recipe/pending/{id}` - reject a recipe, or clear one family-recipes has published (admin key)

A submitted recipe waits as `PENDING` until it is approved from home-page. family-recipes only
publishes `APPROVED` recipes, then deletes them.

The database is in-memory, so pending recipes are also kept as one file each (`recipes/<id>.json`) in the
private [family-recipes-pending](https://github.com/rbrock44/family-recipes-pending) repo. Every submit,
approve and delete is written there first (the request fails with `502` if GitHub can't take it), and the
files are loaded back in on startup. Ids are time-based, so they never repeat one already stored.

Example:

```bash
curl "http://localhost:8090/cleaning-schedule/week?startDate=2026-05-31"
```

Protected write example:

```bash
curl -X POST "http://localhost:8090/recipe/pending" \
  -H "Content-Type: application/json" \
  -H "X-API-Key: your_submit_key" \
  -d '{"name":"Recipe Name","author":"Someone","category":1,"ingredients":[],"instructions":"Cook it"}'
```

---

## Technologies

- Language: `Kotlin 2`
- Framework: `Spring Boot 4`
- Build Tool: `Gradle (Kotlin DSL)`
- Java Version: `21`
- Database: `H2 (in-memory)`, with pending recipes also stored in a private GitHub repo
- Parsing/Scraping: `Jsoup`
- API Docs: `springdoc-openapi 3` (OpenAPI 3 + Swagger UI)
- Testing: `JUnit 6`, `Spring Boot Test`, `Mockito 5`
- Deployment: `Heroku`

---

## Getting Started (Local Setup)

- Install [Java 21](https://adoptium.net/)
- Clone the [repo](https://github.com/rbrock44/home-page-api)

Environment variables:

- `API_KEY=your_secret_key` — **required**, even locally; the app fails to start without it. The recipe admin key: reading, approving and deleting on `/recipe/pending`
- `RECIPE_SUBMIT_API_KEY=your_secret_key` — optional. The key add-recipe ships to submit recipes; if unset, every submission is rejected
- `CLEANING_SCHEDULE_API_KEY=your_secret_key` — optional. Protects the write routes on `/cleaning-schedule`; if unset, those routes reject every request rather than being open
- `GITHUB_PENDING_TOKEN=your_github_token` — optional locally, needed in production. A fine-grained token with **Contents: read and write** on `family-recipes-pending` only; it keeps pending recipes across restarts. If unset, recipes live only in memory
- `GITHUB_DISPATCH_TOKEN=your_github_token` — optional. Enables the `repository_dispatch` sent to `family-recipes` when a recipe is approved; if unset, the dispatch is skipped (logged, not an error)

### Run Locally

```bash
./gradlew bootRun
```

The app runs on `http://localhost:8090` by default.

### Test

- Unit/Integration
  - `./gradlew test`
- Single test class
  - `./gradlew test --tests "com.projects.homepageapi.services.CleaningScheduleServiceTest"`

### GitHub Actions

- `deploy.yml`
    - Trigger: push to `master`
    - Steps: runs `./gradlew test`, then pushes the code to Heroku, which builds and releases it
    - Required secrets:
        - `HEROKU_API_KEY`: Heroku API key used for the push

### Build

Run `./gradlew build` to compile and package the project.

Build artifacts are generated under `build/libs/`.

### Deploy

This application is hosted on Heroku.

Pushing to `master` on GitHub automatically triggers a [GitHub Action](.github/workflows/deploy.yml) that deploys to Heroku - no manual step needed.

To deploy manually instead:

```bash
git push heroku master
```

Heroku handles SSL for the deployed app.

---

## How to Contribute

Found a typo or a small, obvious fix? Open a PR directly.
Want to change behavior or add something bigger? Open an issue first so we can talk it through before you put in the work.
