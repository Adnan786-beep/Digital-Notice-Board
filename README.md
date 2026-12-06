# GNIMS Digital Notice Board

A GNIMS campus notice board with student, teacher, and coordinator sign-in, searchable notices, category filters, questions/replies, and faculty notice management.

Teachers can attach JPG, PNG, WEBP, or PDF files up to 4 MB to a notice. The Java/MySQL portal stores attachment Data URIs and filenames in the `notices` table; its startup schema setup adds the nullable columns to existing databases. The static browser demo stores its attachments in that browser's IndexedDB, separately from its local notice metadata.

The database-backed Java portal seeds these GNIMS accounts: `adnan.nagarwala@gnims.com` (student), `ifrah.teacher@gnims.com` (Advanced Java), `mansi@gnims.com` (Software Project Management), `lohita@gnims.com` (Digital Marketing), and `ifrah.kampoo@gnims.com` (MCA coordinator). The startup migration adds nullable user and notice subjects, student roll numbers, faculty ownership, and cascading notice comments. Teachers and coordinators publish through a modal form; subject badges appear on notices. Professor views/actions are limited to their own notices; students see active notices; coordinators can review/manage all notices. Seed passwords are demo credentials and must be replaced before production use.

## Run locally

Open `public/index.html` in a browser, or serve the project root with any static-file server:

```powershell
Set-Location public
python -m http.server 8000
```

Then visit `http://localhost:8000/`.

The static Vercel page is a browser-only demo: its listed demo accounts are validated in frontend code and its notices, comments, and attachments are stored only in that browser. It is not secure authentication and does not share content between visitors. **Forgot password?** displays contact guidance only; it does not send a reset email. For database-backed accounts, notice permissions, and shared comments, run the Java/MySQL server.

## Deploy to Vercel

This project includes a static Vercel configuration. The Java Swing application and its Java HTTP server are not run by this static deployment, so the static demo does not connect to MySQL or share notices between visitors.

1. Push the project to a GitHub repository.
2. In [Vercel](https://vercel.com/new), choose **Add New → Project** and import that repository.
3. Keep the framework preset as **Other**. The project is configured to serve the `public` directory; no build command or environment variables are needed for this demo.
4. Choose **Deploy**. Vercel will provide a public preview URL. Future pushes to the connected branch trigger a redeploy.

If you use a manual file upload instead of importing the repository, upload all three files from `public` (`index.html`, `app.css`, and `app.js`) together. Uploading only `index.html` leaves the page without its styles and interactions.

## Important database credential action

A database password was previously embedded in `src/WebPortalServer.java`. It has been removed from the current source, but anyone with access to the repository history may still be able to retrieve it. Rotate the Aiven database password immediately, update any systems that use it, and remove the exposed value from Git history if the repository is public or shared. Do not put database credentials in frontend files or commit them to Git.

The existing Java app can still be run separately where a Java runtime and database are available. Its database settings should be supplied through environment variables; a static Vercel site does not provide a Java server or connect this demo UI to that database.
