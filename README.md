# GNIMS Digital Notice Board

A GNIMS campus notice board with student, teacher, and coordinator sign-in, searchable notices, category filters, questions/replies, and faculty notice management.

Teachers can attach JPG, PNG, WEBP, or PDF files up to 4 MB to a notice. The Java/MySQL portal stores attachment Data URIs and filenames in the `notices` table; its startup schema setup adds the nullable columns to existing databases. The static browser demo stores its attachments in that browser's IndexedDB, separately from its local notice metadata.

The database-backed Java portal seeds these GNIMS accounts: `adnan.nagarwala@gnims.com` (student), `ifrah.teacher@gnims.com` (Advanced Java), `mansi@gnims.com` (Software Project Management), `lohita@gnims.com` (Digital Marketing), and `ifrah.kampoo@gnims.com` (MCA coordinator). The startup migration adds nullable user and notice subjects, student roll numbers, faculty ownership, and cascading notice comments. Teachers and coordinators publish through a modal form; subject badges appear on notices. Professor views/actions are limited to their own notices; students see active notices; coordinators can review/manage all notices. Seed passwords are demo credentials and must be replaced before production use.

## Run locally

Install dependencies, configure the required database and session environment variables in `.env.local`, and start the local web app:

```powershell
npm install
npm run dev
```

Put `DB_HOST`, `DB_NAME`, `DB_USER`, and a random `SESSION_SECRET` (at least 32 characters) in `.env.local`. Set `DB_PASS` to your MySQL password; it may be empty for a passwordless local account. Set `DB_PORT` or `DB_SSL_CA` if your MySQL host requires them. For local MySQL without SSL, set `DB_SSL=false`. The local server binds to `127.0.0.1` and serves the API routes as well as the frontend. Opening `public/index.html` or using a static-only server will produce an authentication-service error because it cannot run those API routes. Never commit `.env.local` or database credentials.

For a local screenshot/demo without MySQL, set `DEMO_MODE=true` in `.env.local` and restart `npm run dev`. This enables local-only demo sign-in in the development server (it does not affect Vercel or save account changes). Use `adnan.nagarwala@gnims.com` / `student123` with the Student role, or `ifrah.teacher@gnims.com` / `teacher123` with the Teacher / Professor role. Demo mode is for local screenshots only, not production authentication.

The browser UI uses the Vercel API for sign-in, session restoration, sign-out, and password changes. Notice data, comments, and attachments in the static browser UI remain local to each browser; use the Java/MySQL server for shared notice publishing, role-based notice permissions, attachments, and comments. **Forgot password?** displays contact guidance only; it does not send a reset email.

## Deploy to Vercel

This project serves the static frontend from `public` and deploys the Node.js serverless functions in `api`. The Java Swing application and Java HTTP server are not run by Vercel. The Vercel APIs use MySQL for account authentication and password changes; the browser notice feed is still local to each visitor.

1. Push the project to a GitHub repository.
2. In [Vercel](https://vercel.com/new), choose **Add New → Project** and import that repository.
3. Keep the framework preset as **Other**. The project serves the `public` directory and includes `/api` functions.
4. Configure these environment variables in the Vercel project before deploying:
   - `DB_HOST`, `DB_NAME`, `DB_USER`, and `DB_PASS` (or `DB_PASSWORD`) for the MySQL account database.
   - `DB_PORT` (optional; defaults to `3306`).
   - `DB_SSL_CA` (optional CA certificate). SSL is enabled by default with certificate verification disabled for Aiven compatibility; provide the CA to enable certificate verification. Set `DB_SSL=false` only when your database explicitly requires an unencrypted connection.
   - `SESSION_SECRET`, a random secret of at least 32 characters used to sign the eight-hour authentication cookie.
5. On the first Vercel login, the API creates or migrates the `users` table and inserts the five GNIMS accounts if missing. It refreshes account profile/role details while preserving existing passwords. The Java server also initializes and seeds the shared database when it first connects.
6. Choose **Deploy**. Vercel will provide a public URL. Future pushes to the connected branch trigger a redeploy.

If you use a manual file upload instead of importing the repository, deploy the full repository. Uploading only the files from `public` omits the API functions and required server-side dependencies.

## Important database credential action

A database password was previously embedded in `src/WebPortalServer.java`. It has been removed from the current source, but anyone with access to the repository history may still be able to retrieve it. Rotate the Aiven database password immediately, update any systems that use it, and remove the exposed value from Git history if the repository is public or shared. Do not put database credentials in frontend files or commit them to Git.

The current MySQL schema stores passwords in plaintext to remain compatible with the existing Java portal. Treat the demo credentials as temporary and do not use this configuration for production accounts until password hashing and a coordinated Java/Vercel migration are implemented.

The existing Java app can still be run separately where a Java runtime and database are available. Its database settings should be supplied through environment variables. The Vercel APIs and Java portal can share the MySQL account database, but their notice feeds are currently separate.
