import { APP_STORE_URL, type Locale, PLAY_STORE_URL } from "../../core/copy";
import { email, IMAGE } from "../email";

// Play attributes installs from this email to utm_source=waitlist
const PLAY_LINK = `${PLAY_STORE_URL}&referrer=utm_source%3Dwaitlist%26utm_medium%3Demail%26utm_campaign%3Dandroid_launch`;

const screens = (locale: Locale) => `app-store/raw-android-1.2/${locale}/light`;

// the Android waitlist on 2026-11-26: the iOS launch email with Google Play in place of the App Store
export default email({
  slug: "2026-11-android-launch",
  locales: ["ro", "en"],
  subject: {
    ro: "Busu Cluj e pe Android",
    en: "Busu Cluj is on Android",
  },
  preview: {
    ro: "A apărut. Încearc-o și spune-mi ce crezi.",
    en: "It's out. Try it and tell me what you think.",
  },
  body: {
    ro: [
      "Salut, sunt Mihai.",
      "Acum ceva timp te-ai înscris pe busu-cluj.app ca să afli când apare aplicația.",
      "A apărut. Busu Cluj e acum pe Google Play.",
      "Deschizi aplicația și vezi live unde e fiecare autobuz, tramvai și troleibuz din Cluj. Ce bus vine în stația ta, în cât timp ajunge și orarul complet, fără cont și fără reclame.",
      "Sunt destul de mândru de ea, dar sunt subiectiv. Încearc-o și decide tu.",
      `👉 [Descarc-o din Google Play](${PLAY_LINK})`,
      "Și dacă îți place, un rating pe Google Play mă ajută enorm. Dacă nu, spune-mi de ce.",
      "Ce ți-ar plăcea să facă Busu Cluj în plus?",
      "Dă reply. Citesc toate răspunsurile.",
      "- Mihai",
      IMAGE,
      "P.S. Nu uita, vinerea transportul în comun e gratuit. Busu Cluj îți poate da un reminder dimineața, ca să nu-ți mai iei bilet degeaba.",
      `P.P.S. Ai prieteni cu iPhone? Busu Cluj e și în [App Store](${APP_STORE_URL}).`,
    ],
    en: [
      "Hey, I'm Mihai.",
      "A while ago you signed up on busu-cluj.app to hear when the app was out.",
      "It's out. Busu Cluj is on Google Play now.",
      "Open it and you see every bus, tram and trolleybus in Cluj, live. Which bus is coming to your stop, how long until it gets there, and the full timetable. No account, no ads.",
      "I'm pretty proud of it, but hey, I'm biased. Try it and decide for yourself.",
      `👉 [Get it on Google Play](${PLAY_LINK})`,
      "If you like it, a rating on Google Play helps a ton. If you don't, tell me why.",
      "What should Busu Cluj do next?",
      "Just hit reply. I read all of them.",
      "- Mihai",
      IMAGE,
      "P.S. Don't forget, public transport in Cluj is free on Fridays. Busu Cluj can send you a reminder in the morning, so you stop buying tickets you don't need.",
      `P.P.S. Know someone with an iPhone? Busu Cluj is on the [App Store](${APP_STORE_URL}) too.`,
    ],
  },
  image: {
    source: {
      card: {
        device: "android",
        tagline: {
          ro: "Autobuzele din Cluj,\nlive pe hartă.",
          en: "Cluj buses,\nlive on the map.",
        },
        screens: [
          {
            ro: `${screens("ro")}/03-live-102-low.png`,
            en: `${screens("en")}/03-live-102-low.png`,
          },
          {
            ro: `${screens("ro")}/08-schedules-favourites.png`,
            en: `${screens("en")}/08-schedules-favourites.png`,
          },
        ],
      },
    },
    alt: {
      ro: "Busu Cluj: autobuzele din Cluj, live pe hartă",
      en: "Busu Cluj: Cluj buses, live on the map",
    },
    href: PLAY_LINK,
  },
  footer: {
    ro: "Primești mailul ăsta pentru că te-ai înscris pe busu-cluj.app.",
    en: "You're getting this because you signed up on busu-cluj.app.",
  },
});
