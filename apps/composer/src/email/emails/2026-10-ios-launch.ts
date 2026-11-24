import { APP_STORE_URL } from "../../core/copy";
import { email, IMAGE } from "../email";

// sent 2026-10-27 to the iOS waitlist (Resend broadcasts "Launch: waitlist RO/EN"); kept as sent
export default email({
  slug: "2026-10-ios-launch",
  locales: ["ro", "en"],
  subject: {
    ro: "Busu Cluj e în App Store",
    en: "Busu Cluj is on the App Store",
  },
  preview: {
    ro: "A apărut. Încearc-o și spune-mi ce crezi.",
    en: "It's out. Try it and tell me what you think.",
  },
  body: {
    ro: [
      "Salut, sunt Mihai.",
      "Acum ceva timp te-ai înscris pe busu-cluj.app ca să afli când apare aplicația.",
      "A apărut. De azi Busu Cluj e în App Store.",
      "Deschizi aplicația și vezi live unde e fiecare autobuz, tramvai și troleibuz din Cluj. Ce vine în stația ta, în cât timp ajunge și orarul complet, fără cont și fără reclame.",
      "Sunt destul de mândru de ea, dar sunt subiectiv. Încearc-o și decide tu.",
      `👉 [Descarc-o din App Store](${APP_STORE_URL})`,
      "Și dacă îți place, un rating în App Store mă ajută enorm. Dacă nu, spune-mi de ce.",
      "Ce ți-ar plăcea să facă Busu Cluj în plus?",
      "Dă reply. Citesc toate răspunsurile.",
      "- Mihai",
      IMAGE,
      "P.S. Nu uita, vinerea transportul în comun e gratuit. Busu Cluj îți poate da un reminder dimineața, ca să nu-ți mai iei bilet degeaba.",
      "P.P.S. Ai prieteni cu Android? Versiunea de Android e în testare, se pot înscrie pe [busu-cluj.app/android](https://www.busu-cluj.app/android).",
    ],
    en: [
      "Hey, I'm Mihai.",
      "A while ago you signed up on busu-cluj.app to hear when the app was out.",
      "It's out. Busu Cluj is on the App Store as of today.",
      "Open it and you see every bus, tram and trolleybus in Cluj, live. What's coming to your stop, how long until it gets there, and the full timetable. No account, no ads.",
      "I'm pretty proud of it, but hey, I'm biased. Try it and decide for yourself.",
      `👉 [Get it on the App Store](${APP_STORE_URL})`,
      "If you like it, a rating on the App Store helps a ton. If you don't, tell me why.",
      "What should Busu Cluj do next?",
      "Just hit reply. I read all of them.",
      "- Mihai",
      IMAGE,
      "P.S. Don't forget, public transport in Cluj is free on Fridays. Busu Cluj can send you a reminder in the morning, so you stop buying tickets you don't need.",
      "P.P.S. Know someone on Android? The Android version is in testing, they can sign up at [busu-cluj.app/android](https://www.busu-cluj.app/android).",
    ],
  },
  image: {
    source: {
      url: {
        ro: "https://www.busu-cluj.app/og-ro.jpg",
        en: "https://www.busu-cluj.app/og-en.jpg",
      },
    },
    alt: {
      ro: "Busu Cluj: autobuzele din Cluj, live pe hartă",
      en: "Busu Cluj: Cluj buses, live on the map",
    },
    href: APP_STORE_URL,
  },
  footer: {
    ro: "Primești mailul ăsta pentru că te-ai înscris pe busu-cluj.app.",
    en: "You're getting this because you signed up on busu-cluj.app.",
  },
});
