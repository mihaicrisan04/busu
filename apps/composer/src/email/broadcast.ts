import { join } from "node:path";
import { type Locale, text } from "../core/copy";
import { cardPath, imageUrl, outputDir, sender, shareCard } from "./email";
import { emails } from "./emails";
import { emailHtml, emailText } from "./layout";

// Creates the email in Resend as a draft broadcast to one segment. It never sends:
// sending is Mihai's call, from the Resend dashboard or `resend broadcasts send <id>`.
// SLUG=<slug> LOCALE=<ro|en> SEGMENT=<segment id> [DRY_RUN=1] bun src/email/broadcast.ts
const { SLUG, LOCALE, SEGMENT } = process.env;
const dryRun = process.env.DRY_RUN === "1";
const e = emails.find((x) => x.slug === SLUG);
if (!e) throw new Error(`no email with slug ${SLUG}`);
const locale = LOCALE as Locale;
if (!e.locales.includes(locale)) throw new Error(`${SLUG} has no ${LOCALE}`);
if (!SEGMENT) throw new Error("SEGMENT=<Resend segment id> is required");

// the image must be live on the site, and a rendered card the same file as the local one
if (e.image) {
  const url = imageUrl(e, locale);
  const res = await fetch(url, { method: "HEAD" });
  const problem = !res.ok
    ? `returns ${res.status}`
    : shareCard(e) &&
        Number(res.headers.get("content-length")) !==
          Bun.file(cardPath(e, locale)).size
      ? "differs from the local card"
      : undefined;
  if (problem && !dryRun)
    throw new Error(`${url} ${problem}: merge and deploy the landing first`);
  if (problem) console.warn(`  ! ${url} ${problem}`);
}

const dir = outputDir(e, locale);
const htmlFile = join(dir, "email.html");
const textFile = join(dir, "email.txt");
await Bun.write(htmlFile, emailHtml(e, locale));
await Bun.write(textFile, emailText(e, locale));

const args = [
  "resend",
  "broadcasts",
  "create",
  "--name",
  `${e.slug} (${locale})`,
  "--from",
  sender.from,
  "--reply-to",
  sender.replyTo,
  "--subject",
  text(e.subject, locale),
  "--preview-text",
  text(e.preview, locale),
  "--segment-id",
  SEGMENT,
  "--topic-id",
  sender.topicId,
  "--html-file",
  htmlFile,
  "--text-file",
  textFile,
  "--json",
];
if (dryRun) {
  console.log(
    args.map((a) => (/\s/.test(a) ? JSON.stringify(a) : a)).join(" "),
  );
} else {
  const proc = Bun.spawnSync(args, { stdout: "inherit", stderr: "inherit" });
  if (proc.exitCode !== 0)
    throw new Error(`resend exited with ${proc.exitCode}`);
}
