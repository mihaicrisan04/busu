// Classes a library creates by name at runtime: when R8 drops their constructor the app still builds and
// opens, but home screen widgets never draw. Only a release build shows it, so the upload checks its mapping.
const CREATED_BY_NAME = [
  "androidx.work.OverwritingInputMerger",
  "androidx.work.impl.WorkDatabase_Impl",
  "androidx.glance.session.SessionWorker",
];

/** The classes above that no longer have their name or a constructor in an R8 mapping.txt. */
export function strippedConstructors(mapping: string): string[] {
  return CREATED_BY_NAME.filter((name) => {
    const header = `\n${name} -> ${name}:\n`;
    const start = mapping.indexOf(header);
    if (start < 0) return true;
    const body = mapping.slice(start + header.length);
    const nextClass = body.search(/^[^\s#]/m);
    return !/ -> <init>$/m.test(
      nextClass < 0 ? body : body.slice(0, nextClass),
    );
  });
}
