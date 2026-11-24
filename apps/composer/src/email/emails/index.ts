import type { Email } from "../email";
import iosLaunch from "./2026-10-ios-launch";
import androidLaunch from "./2026-11-android-launch";

// newest first; `mise run email:render` renders every one, `SLUG=<slug>` one
export const emails: Email[] = [androidLaunch, iosLaunch];
