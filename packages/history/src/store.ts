import { mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { type DuckDBConnection, DuckDBInstance } from "@duckdb/node-api";

export type HistoryTable = "tripRuns" | "etaErrors" | "etaAccuracyDaily";
export type Row = { _id: string; _creationTime: number } & Record<
  string,
  unknown
>;

// [column, Convex field, type, "null" when optional]. A timestamp arrives as
// epoch ms.
type Column = [name: string, field: string, type: string, nullable?: "null"];

type Spec = {
  name: string;
  columns: Column[];
  key: string[];
  // runs and errors never change once written; a day's accuracy is replaced
  onConflict: "ignore" | "replace";
};

export const TABLES: Record<HistoryTable, Spec> = {
  tripRuns: {
    name: "trip_runs",
    columns: [
      ["id", "_id", "varchar"],
      ["created_at", "_creationTime", "double"],
      ["service_date", "serviceDate", "date"],
      ["day_kind", "dayKind", "varchar"],
      ["route_id", "routeId", "integer"],
      ["shape_id", "shapeId", "varchar"],
      ["trip_id", "tripId", "varchar"],
      ["label", "label", "varchar"],
      ["started_at", "startedAt", "timestamp"],
      ["scheduled_departure", "scheduledDeparture", "timestamp", "null"],
      ["passes", "passes", "struct(i integer, t integer)[]"],
    ],
    key: ["id"],
    onConflict: "ignore",
  },
  etaErrors: {
    name: "eta_errors",
    columns: [
      ["id", "_id", "varchar"],
      ["created_at", "_creationTime", "double"],
      ["source", "source", "varchar"],
      ["horizon_seconds", "horizonSeconds", "double"],
      ["error_seconds", "errorSeconds", "double"],
      ["resolved_at", "at", "timestamp"],
      ["route_id", "routeId", "integer", "null"],
      ["stop_id", "stopId", "integer", "null"],
      ["service_date", "serviceDate", "date", "null"],
      ["slot", "slot", "integer", "null"],
    ],
    key: ["id"],
    onConflict: "ignore",
  },
  etaAccuracyDaily: {
    name: "eta_accuracy_daily",
    columns: [
      ["service_date", "serviceDate", "date"],
      ["source", "source", "varchar"],
      ["horizon", "horizon", "varchar"],
      ["created_at", "_creationTime", "double"],
      ["day_kind", "dayKind", "varchar"],
      ["samples", "samples", "integer"],
      ["mae_seconds", "maeSeconds", "double"],
      ["p80_seconds", "p80Seconds", "double"],
      ["bias_seconds", "biasSeconds", "double"],
    ],
    key: ["service_date", "source", "horizon"],
    onConflict: "replace",
  },
};

const tableDdl = ({ columns, key }: Spec) =>
  [
    ...columns.map(
      ([name, , type, nullable]) =>
        `${name} ${type}${nullable ? "" : " not null"}`,
    ),
    `primary key (${key.join(", ")})`,
  ].join(", ");

// how read_json parses each field of a pulled page
const jsonColumns = ({ columns }: Spec) =>
  columns
    .map(
      ([, field, type]) =>
        `"${field}": '${type === "timestamp" ? "bigint" : type}'`,
    )
    .join(", ");

const selectFields = ({ columns }: Spec) =>
  columns
    .map(([, field, type]) =>
      type === "timestamp" ? `epoch_ms("${field}")` : `"${field}"`,
    )
    .join(", ");

export type Store = Awaited<ReturnType<typeof openStore>>;

export async function openStore(
  path: string,
  { readOnly = false }: { readOnly?: boolean } = {},
) {
  const instance = await DuckDBInstance.create(
    path,
    readOnly ? { access_mode: "READ_ONLY" } : {},
  );
  const db: DuckDBConnection = await instance.connect();
  // ad hoc queries read the store and nothing else on the box
  if (readOnly) await db.run("set enable_external_access = false");
  else {
    for (const spec of Object.values(TABLES)) {
      await db.run(
        `create table if not exists ${spec.name} (${tableDdl(spec)})`,
      );
    }
    await db.run(`create table if not exists archived_weeks (
      table_name varchar, week date, rows integer not null,
      archived_at timestamp not null, primary key (table_name, week))`);
  }
  const scratch = await mkdtemp(join(tmpdir(), "busu-history-"));

  return {
    // the newest row kept, where the next pull of `table` starts
    async cursor(table: HistoryTable): Promise<number | null> {
      const reader = await db.runAndReadAll(
        `select max(created_at) as at from ${TABLES[table].name}`,
      );
      const at = reader.getRowObjects()[0]?.at;
      return typeof at === "number" ? at : null;
    },

    // writes a pulled page in one statement, so a crash keeps all or none of it
    async write(table: HistoryTable, rows: Row[]) {
      if (rows.length === 0) return;
      const spec = TABLES[table];
      const file = join(scratch, `${table}.json`);
      await writeFile(file, rows.map((row) => JSON.stringify(row)).join("\n"));
      await db.run(
        `insert or ${spec.onConflict} into ${spec.name}
         select ${selectFields(spec)}
         from read_json('${file}', format = 'newline_delimited', columns = {${jsonColumns(spec)}})`,
      );
    },

    // service weeks (from Monday) of `table` that end on or before `until`
    // and aren't archived yet
    async unarchivedWeeks(table: HistoryTable, until: string) {
      const { name } = TABLES[table];
      const reader = await db.runAndReadAll(
        `select distinct strftime(date_trunc('week', service_date), '%Y-%m-%d') as week
         from ${name}
         where date_trunc('week', service_date) + interval 7 day <= '${until}'::date
           and date_trunc('week', service_date) not in
             (select week from archived_weeks where table_name = '${name}')
         order by week`,
      );
      return reader.getRowObjects().map((row) => row.week as string);
    },

    // one service week of `table` as a Parquet file in the scratch dir, or the
    // whole table when no week is given
    async exportParquet(table: HistoryTable, week?: string) {
      const { name } = TABLES[table];
      const file = join(scratch, `${name}-${week ?? "all"}.parquet`);
      const where = week
        ? `where date_trunc('week', service_date) = '${week}'::date`
        : "";
      await db.run(
        `copy (select * from ${name} ${where} order by created_at)
         to '${file}' (format parquet, compression zstd)`,
      );
      return file;
    },

    async markArchived(table: HistoryTable, week: string) {
      const { name } = TABLES[table];
      await db.run(
        `insert into archived_weeks
         select '${name}', '${week}'::date, count(*), now()
         from ${name} where date_trunc('week', service_date) = '${week}'::date`,
      );
    },

    async count(table: HistoryTable) {
      const reader = await db.runAndReadAll(
        `select count(*)::integer as n from ${TABLES[table].name}`,
      );
      return reader.getRowObjects()[0].n as number;
    },

    async sql(query: string) {
      const reader = await db.runAndReadAll(query);
      return { columns: reader.columnNames(), rows: reader.getRowsJson() };
    },

    async close() {
      if (!readOnly) await db.run("checkpoint");
      db.closeSync();
      instance.closeSync();
      await rm(scratch, { recursive: true, force: true });
    },
  };
}
