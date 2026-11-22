#!/usr/bin/env bun
// busu-history: the ETA history store on mihais-box (BUSU-121, infra/history).
//   busu-history pull          copy new runs, errors and daily accuracy from prod
//   busu-history sql "<query>"  read-only SQL over the store, printed as JSON lines
//   busu-history counts        rows per table
//   busu-history archive       closed service weeks as Parquet to R2
// Settings from env: HISTORY_DB, CONVEX_URL, CONVEX_ADMIN_KEY_FILE, and for
// archive R2_ENDPOINT, R2_BUCKET, R2_PREFIX, R2_ACCESS_KEY_ID_FILE,
// R2_SECRET_ACCESS_KEY_FILE.
import { readFile } from "node:fs/promises";
import { S3Client } from "bun";
import { archive } from "./archive";
import { convexPage } from "./convex";
import { pullTable } from "./pull";
import { type HistoryTable, openStore, TABLES } from "./store";

const env = (name: string) => {
  const value = process.env[name];
  if (!value) throw new Error(`${name} is not set`);
  return value;
};

const secret = async (name: string) =>
  (await readFile(env(name), "utf8")).trim();

const tables = Object.keys(TABLES) as HistoryTable[];
const [command, ...args] = process.argv.slice(2);

switch (command) {
  case "pull": {
    const page = convexPage(
      env("CONVEX_URL"),
      await secret("CONVEX_ADMIN_KEY_FILE"),
    );
    const store = await openStore(env("HISTORY_DB"));
    try {
      for (const table of tables) {
        const started = Date.now();
        const pulled = await pullTable(store, page, table);
        console.log(
          `${table}: ${pulled} pulled, ${await store.count(table)} kept, ${Date.now() - started} ms`,
        );
      }
    } finally {
      await store.close();
    }
    break;
  }
  case "archive": {
    const r2 = new S3Client({
      endpoint: env("R2_ENDPOINT"),
      bucket: env("R2_BUCKET"),
      accessKeyId: await secret("R2_ACCESS_KEY_ID_FILE"),
      secretAccessKey: await secret("R2_SECRET_ACCESS_KEY_FILE"),
    });
    const prefix = env("R2_PREFIX");
    const store = await openStore(env("HISTORY_DB"));
    try {
      const keys = await archive(store, async (key, file) => {
        await r2.write(`${prefix}/${key}`, Bun.file(file));
      });
      for (const key of keys) console.log(`uploaded ${prefix}/${key}`);
    } finally {
      await store.close();
    }
    break;
  }
  case "sql":
  case "counts": {
    const store = await openStore(env("HISTORY_DB"), { readOnly: true });
    try {
      if (command === "counts") {
        for (const table of tables) {
          console.log(`${TABLES[table].name}\t${await store.count(table)}`);
        }
      } else {
        const { columns, rows } = await store.sql(args.join(" "));
        for (const row of rows) {
          console.log(
            JSON.stringify(
              Object.fromEntries(columns.map((c, i) => [c, row[i]])),
            ),
          );
        }
      }
    } finally {
      await store.close();
    }
    break;
  }
  default:
    console.error('usage: busu-history <pull|archive|counts|sql "<query>">');
    process.exit(1);
}
