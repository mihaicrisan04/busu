import { mkdtemp, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { type DuckDBConnection, DuckDBInstance } from "@duckdb/node-api";

export type HistoryTable = "tripRuns" | "etaErrors" | "etaAccuracyDaily";
export type Row = { _id: string; _creationTime: number } & Record<
  string,
  unknown
>;

type Spec = {
  name: string;
  columns: string;
  // Convex field → type, as read_json parses a pulled page
  fields: Record<string, string>;
  select: string;
  // runs and errors never change once written; a day's accuracy is replaced
  onConflict: "ignore" | "replace";
};

export const TABLES: Record<HistoryTable, Spec> = {
  tripRuns: {
    name: "trip_runs",
    columns: `id varchar primary key, created_at double not null,
      service_date date not null, day_kind varchar not null,
      route_id integer not null, shape_id varchar not null,
      trip_id varchar not null, label varchar not null,
      started_at timestamp not null, scheduled_departure timestamp,
      passes struct(i integer, t integer)[] not null`,
    fields: {
      _id: "varchar",
      _creationTime: "double",
      serviceDate: "date",
      dayKind: "varchar",
      routeId: "integer",
      shapeId: "varchar",
      tripId: "varchar",
      label: "varchar",
      startedAt: "bigint",
      scheduledDeparture: "bigint",
      passes: "struct(i integer, t integer)[]",
    },
    select: `_id, _creationTime, serviceDate, dayKind, routeId, shapeId,
      tripId, label, epoch_ms(startedAt), epoch_ms(scheduledDeparture), passes`,
    onConflict: "ignore",
  },
  etaErrors: {
    name: "eta_errors",
    columns: `id varchar primary key, created_at double not null,
      source varchar not null, horizon_seconds double not null,
      error_seconds double not null, resolved_at timestamp not null,
      route_id integer, stop_id integer, service_date date, slot integer`,
    fields: {
      _id: "varchar",
      _creationTime: "double",
      source: "varchar",
      horizonSeconds: "double",
      errorSeconds: "double",
      at: "bigint",
      routeId: "integer",
      stopId: "integer",
      serviceDate: "date",
      slot: "integer",
    },
    select: `_id, _creationTime, source, horizonSeconds, errorSeconds,
      epoch_ms("at"), routeId, stopId, serviceDate, slot`,
    onConflict: "ignore",
  },
  etaAccuracyDaily: {
    name: "eta_accuracy_daily",
    columns: `service_date date not null, source varchar not null,
      horizon varchar not null, created_at double not null,
      day_kind varchar not null, samples integer not null,
      mae_seconds double not null, p80_seconds double not null,
      bias_seconds double not null,
      primary key (service_date, source, horizon)`,
    fields: {
      serviceDate: "date",
      source: "varchar",
      horizon: "varchar",
      _creationTime: "double",
      dayKind: "varchar",
      samples: "integer",
      maeSeconds: "double",
      p80Seconds: "double",
      biasSeconds: "double",
    },
    select: `serviceDate, source, horizon, _creationTime, dayKind, samples,
      maeSeconds, p80Seconds, biasSeconds`,
    onConflict: "replace",
  },
};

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
      await db.run(`create table if not exists ${spec.name} (${spec.columns})`);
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
      const fields = Object.entries(spec.fields)
        .map(([name, type]) => `"${name}": '${type}'`)
        .join(", ");
      await db.run(
        `insert or ${spec.onConflict} into ${spec.name}
         select ${spec.select}
         from read_json('${file}', format = 'newline_delimited', columns = {${fields}})`,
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
