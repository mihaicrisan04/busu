export type Locale = "ro" | "en";

export const CONTACT_EMAIL = "crisanmihai2004@gmail.com";

// [bus] [tram] tokens are swapped for inline SVG glyphs at render time
export const strings = {
  ro: {
    title: "Busu Cluj · autobuzele din Cluj, live pe hartă",
    description:
      "Vezi fiecare autobuz, tramvai și troleibuz din Cluj‑Napoca live pe hartă. Poziții reale, nu estimări.",
    label: "Busu Cluj",
    headline:
      "Aplicația Tranzy [bus]\npe care ar fi trebuit\nsă o primim [tram]",
    emailPlaceholder: "emailul tău",
    cta: "Intră pe listă",
    joined: "Ești pe listă! Te anunț când apare Busu.",
    already: "Ești deja pe listă, mulțumesc!",
    invalid: "Emailul nu pare valid.",
    error: "Ceva n-a mers. Mai încearcă.",
    laurels: [
      { top: "Cu date", bottom: "GTFS live" },
      { top: "Făcut pentru", bottom: "Cluj‑Napoca" },
    ],
    statements: [
      "Datele Tranzy sunt bune. Aplicația nu. Busu ia aceleași date și le pune într-o formă pe care chiar o poți folosi.",
      "Fiecare autobuz, tramvai și troleibuz din Cluj, live. Alegi linia, vezi stațiile și știi exact unde ți-e autobuzul.",
      "Nativ pentru iPhone. Fără cont, fără reclame, fără fluff.",
    ],
    features: {
      title: "Tot ce-ți trebuie, la un tap",
      items: [
        {
          screen: "map",
          title: "Harta live",
          body: "Toate vehiculele din oraș, actualizate la câteva secunde. Atingi unul și vezi traseul.",
        },
        {
          screen: "timetable",
          title: "Orarul complet",
          body: "Plecările pe zile, cu următoarea cursă evidențiată. Direct în foaia liniei.",
        },
        {
          screen: "stops",
          title: "Stațiile pe traseu",
          body: "Toate opririle, cu liniile care trec prin fiecare. Atingi o stație și vezi ce urmează.",
        },
        {
          screen: "stop",
          title: "Sosiri în stație",
          body: "Cine vine, în cât timp și la câte stații distanță e. Live, nu din orar.",
        },
      ],
    },
    showcase: {
      favourites: {
        title: "Liniile tale, primele",
        body: "Salvezi o linie cu o stea și o ai mereu sus în Orare, cu următoarea plecare.",
      },
      search: {
        title: "Cauți ca pe telefon",
        body: "Tastezi numărul liniei și gata. Fără tastatură întreagă, fără scroll.",
      },
      dark: {
        title: "Frumoasă și noaptea",
        body: "Mod întunecat pentru tot: hartă, orare, foaia liniei.",
      },
    },
    finalTitle: "Fii primul care o folosește",
    androidBadge: "Ai Android? Vine și acolo",
    navContact: "Contact",
    contactCopied: "Email copiat!",
    navToggle: "EN",
    navToggleHref: "/en/",
    footerContact: "Contact",
    footerAppStore: "App Store în curând",
    footerPrivacy: "Confidențialitate",
    footerPrivacyHref: "/privacy/",
    footerTerms: "Termeni",
    footerTermsHref: "/terms/",
    footerHelp: "Ajutor",
    footerHelpHref: "/help/",
    footerCreditPre: "Făcut în Cluj‑Napoca de",
    footerCreditName: "Mihai Crișan",
    privacy: {
      title: "Politica de confidențialitate",
      updated: "Actualizată: 9 iulie 2026",
      sections: [
        {
          h: "Ce colectez",
          p: "Doar emailul pe care îl introduci în formularul de waitlist și limba paginii (română sau engleză).",
        },
        {
          h: "Cum îl folosesc",
          p: "Îți trimit noutăți despre lansarea Busu. Atât. Fără marketing de la terți, fără spam.",
        },
        {
          h: "Unde e stocat",
          p: "Emailul e stocat securizat în Convex, backend-ul aplicației.",
        },
        {
          h: "Ce nu fac",
          p: "Nu vând, nu închiriez și nu partajez emailul tău cu nimeni.",
        },
        {
          h: "Cookie-uri și tracking",
          p: "Pagina nu folosește cookie-uri și nu are analytics.",
        },
        {
          h: "Ștergere",
          p: "Vrei să fii scos de pe listă? Scrie-mi la crisanmihai2004@gmail.com și șterg emailul imediat.",
        },
      ],
    },
    terms: {
      title: "Termeni și condiții",
      updated: "În vigoare din: 4 august 2026",
      sections: [
        {
          h: "Despre Busu",
          p: "Busu e o aplicație independentă, făcută de o singură persoană în Cluj‑Napoca. Nu sunt afiliat cu CTP Cluj‑Napoca, cu Primăria Cluj‑Napoca sau cu Tranzy.",
        },
        {
          h: "De unde vin datele",
          p: "Pozițiile vehiculelor vin din platforma oficială de date deschise Tranzy, iar orarele din datele publicate de CTP Cluj‑Napoca. Nu produc datele — aplicația doar le afișează.",
        },
        {
          h: "Doar cu titlu informativ",
          p: "Datele în timp real și orarele pot fi întârziate, incomplete sau greșite. Nu garantez acuratețea lor — pentru informații oficiale, verifică sursele CTP Cluj‑Napoca.",
        },
        {
          h: "Gratuită, fără conturi, ca atare",
          p: "Busu e gratuită și nu are conturi de utilizator. Aplicația e oferită „ca atare”, fără garanții de niciun fel, și poate fi modificată sau întreruptă oricând.",
        },
        {
          h: "Limitarea răspunderii",
          p: "Nu răspund pentru pierderi sau daune rezultate din folosirea aplicației — de exemplu un autobuz pierdut din cauza unor date inexacte. Folosești aplicația pe propria răspundere.",
        },
        {
          h: "Modificări",
          p: "Pot actualiza acești termeni oricând. Versiunea curentă e mereu pe această pagină, cu data intrării în vigoare mai sus.",
        },
        {
          h: "Contact",
          p: "Întrebări despre acești termeni? Scrie-mi la crisanmihai2004@gmail.com.",
        },
      ],
    },
    help: {
      title: "Ajutor",
      intro: "Răspunsuri rapide la cele mai frecvente întrebări despre Busu.",
      sections: [
        {
          h: "De unde vin datele live?",
          p: "Pozițiile autobuzelor, tramvaielor și troleibuzelor vin din platforma oficială de date deschise Tranzy și se actualizează automat, la câteva secunde. Poziții reale, nu estimări.",
        },
        {
          h: "De unde vin orarele?",
          p: "Orarele sunt cele oficiale publicate de CTP Cluj‑Napoca. Dacă un orar pare greșit, poți verifica și ctpcj.ro — sursa e aceeași.",
        },
        {
          h: "Unde sunt salvate favoritele?",
          p: "Doar pe telefonul tău. Nu ai nevoie de cont și nimic nu pleacă de pe dispozitiv.",
        },
        {
          h: "La ce folosește locația?",
          p: "Doar ca să-ți arate stațiile și vehiculele din jurul tău pe hartă. O poți activa sau dezactiva oricând din Setări → Busu → Locația.",
        },
        {
          h: "Ce e reminder-ul Vinerea Verde?",
          p: "În fiecare vineri, transportul public din Cluj‑Napoca e gratuit prin programul Vinerea Verde. Busu îți poate aminti vinerea să lași mașina acasă — poți opri reminder-ul din setările aplicației.",
        },
        {
          h: "Contact",
          p: "N-ai găsit răspunsul? Scrie-mi la crisanmihai2004@gmail.com și revin cât de repede pot.",
        },
      ],
    },
    android: {
      title: "Busu Cluj · în curând pe Android",
      headline: "Busu vine [bus]\nși pe Android [tram]",
      sub: "Aceeași hartă live, cu fiecare autobuz, tramvai și troleibuz din Cluj. Lasă-ți emailul și te anunț când apare pe Play Store.",
    },
  },
  en: {
    title: "Busu Cluj · every bus in Cluj, live on your map",
    description:
      "See every bus, tram and trolleybus in Cluj‑Napoca live on the map. Real positions, not guesses.",
    label: "Busu Cluj",
    headline: "The Tranzy [bus]\napp we should\nhave got [tram]",
    emailPlaceholder: "your email",
    cta: "Join the waitlist",
    joined: "You're on the list! I'll let you know when it drops.",
    already: "You're already on the list, thanks!",
    invalid: "That email doesn't look right.",
    error: "Something went wrong. Try again.",
    laurels: [
      { top: "Powered by", bottom: "Live GTFS data" },
      { top: "Built for", bottom: "Cluj‑Napoca" },
    ],
    statements: [
      "Tranzy's data is great. The app isn't. Busu takes the same data and puts it in a form you can actually use.",
      "Every bus, tram and trolleybus in Cluj, live. Pick your line, see the stops, and know exactly where your bus is.",
      "Native for iPhone. No account, no ads, no fluff.",
    ],
    features: {
      title: "Everything you need, one tap away",
      items: [
        {
          screen: "map",
          title: "Live map",
          body: "Every vehicle in the city, refreshed every few seconds. Tap one to see its route.",
        },
        {
          screen: "timetable",
          title: "Full timetable",
          body: "Departures by day, with the next one highlighted. Right inside the line sheet.",
        },
        {
          screen: "stops",
          title: "Stops along the route",
          body: "Every stop, with the lines that pass through it. Tap one to see what's coming.",
        },
        {
          screen: "stop",
          title: "Stop arrivals",
          body: "What's coming, in how long, and how many stops away. Live, not from the schedule.",
        },
      ],
    },
    showcase: {
      favourites: {
        title: "Your lines, first",
        body: "Star a line and it stays at the top of Schedules, next departure included.",
      },
      search: {
        title: "Dial your line",
        body: "Type the line number and you're there. No full keyboard, no scrolling.",
      },
      dark: {
        title: "Looks good at night too",
        body: "Dark mode for everything: map, schedules, line sheet.",
      },
    },
    finalTitle: "Be the first to ride with it",
    androidBadge: "On Android? It's coming too",
    navContact: "Contact",
    contactCopied: "Email copied!",
    navToggle: "RO",
    navToggleHref: "/",
    footerContact: "Contact",
    footerAppStore: "App Store coming soon",
    footerPrivacy: "Privacy policy",
    footerPrivacyHref: "/en/privacy/",
    footerTerms: "Terms",
    footerTermsHref: "/en/terms/",
    footerHelp: "Help",
    footerHelpHref: "/en/help/",
    footerCreditPre: "Crafted in Cluj‑Napoca by",
    footerCreditName: "Mihai Crișan",
    privacy: {
      title: "Privacy policy",
      updated: "Last updated: July 9, 2026",
      sections: [
        {
          h: "What I collect",
          p: "Only the email you type into the waitlist form and the page language (Romanian or English).",
        },
        {
          h: "How I use it",
          p: "I send you news about the Busu launch. That's it. No third-party marketing, no spam.",
        },
        {
          h: "Where it lives",
          p: "Your email is stored securely in Convex, the app's backend.",
        },
        {
          h: "What I don't do",
          p: "I never sell, rent or share your email with anyone.",
        },
        {
          h: "Cookies and tracking",
          p: "This page uses no cookies and no analytics.",
        },
        {
          h: "Deletion",
          p: "Want off the list? Write to crisanmihai2004@gmail.com and I'll delete your email right away.",
        },
      ],
    },
    terms: {
      title: "Terms of service",
      updated: "Effective: August 4, 2026",
      sections: [
        {
          h: "About Busu",
          p: "Busu is an independent app, made by one person in Cluj‑Napoca. I'm not affiliated with CTP Cluj‑Napoca, the Cluj‑Napoca City Hall or Tranzy.",
        },
        {
          h: "Where the data comes from",
          p: "Vehicle positions come from the official Tranzy open-data platform, and schedules from the data published by CTP Cluj‑Napoca. I don't produce the data — the app just displays it.",
        },
        {
          h: "For information only",
          p: "Real-time data and schedules can be delayed, incomplete or wrong. I can't guarantee their accuracy — for official information, check CTP Cluj‑Napoca's sources.",
        },
        {
          h: "Free, no accounts, as-is",
          p: "Busu is free and has no user accounts. The app is provided “as is”, without warranties of any kind, and may change or be discontinued at any time.",
        },
        {
          h: "Limitation of liability",
          p: "I'm not liable for losses or damages that come from using the app — a missed bus because of inaccurate data, for example. You use the app at your own risk.",
        },
        {
          h: "Changes",
          p: "I may update these terms at any time. The current version always lives on this page, with the effective date above.",
        },
        {
          h: "Contact",
          p: "Questions about these terms? Write to crisanmihai2004@gmail.com.",
        },
      ],
    },
    help: {
      title: "Help",
      intro: "Quick answers to the most common questions about Busu.",
      sections: [
        {
          h: "Where does the live data come from?",
          p: "Bus, tram and trolleybus positions come from the official Tranzy open-data platform and refresh automatically, every few seconds. Real positions, not guesses.",
        },
        {
          h: "Where do the schedules come from?",
          p: "Schedules are the official ones published by CTP Cluj‑Napoca. If a schedule looks off, you can double-check ctpcj.ro — the source is the same.",
        },
        {
          h: "Where are my favourites stored?",
          p: "Only on your phone. There's no account, and nothing leaves your device.",
        },
        {
          h: "What is location used for?",
          p: "Only to show nearby stops and vehicles on the map. You can turn it on or off any time from Settings → Busu → Location.",
        },
        {
          h: "What's the Vinerea Verde reminder?",
          p: "Every Friday, public transport in Cluj‑Napoca is free through the Vinerea Verde (Green Friday) program. Busu can remind you on Fridays to leave the car at home — you can turn the reminder off in the app's settings.",
        },
        {
          h: "Contact",
          p: "Didn't find your answer? Write to crisanmihai2004@gmail.com and I'll get back to you as soon as I can.",
        },
      ],
    },
    android: {
      title: "Busu Cluj · coming soon to Android",
      headline: "Busu is coming [bus]\nto Android [tram]",
      sub: "The same live map, with every bus, tram and trolleybus in Cluj. Leave your email and I'll let you know when it lands on the Play Store.",
    },
  },
} as const;

export function t(locale: Locale) {
  return strings[locale];
}
