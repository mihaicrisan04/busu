export type Locale = "ro" | "en";

export const CONTACT_EMAIL = "crisanmihai2004@gmail.com";

// [bus] [bolt] [pin] tokens are swapped for inline SVG glyphs at render time
export const strings = {
  ro: {
    title: "Busu Cluj · autobuzele din Cluj, live pe hartă",
    description:
      "Vezi fiecare autobuz, tramvai și troleibuz din Cluj‑Napoca live pe hartă. Poziții reale, nu estimări.",
    label: "Busu Cluj",
    headline:
      "Aplicația [bus] Tranzy\npe care ar fi trebuit\nsă o [bolt] primim",
    emailPlaceholder: "emailul tău",
    cta: "Intră pe listă",
    joined: "Ești pe listă! Te anunțăm când apare Busu.",
    already: "Ești deja pe listă, mulțumim!",
    invalid: "Emailul nu pare valid.",
    error: "Ceva n-a mers. Mai încearcă.",
    laurels: [
      { top: "Cu date", bottom: "GTFS live" },
      { top: "Făcut pentru", bottom: "Cluj‑Napoca" },
    ],
    statements: [
      "Datele Tranzy sunt bune. Aplicația nu. Busu ia aceleași date live și le face utilizabile.",
      "Fiecare autobuz, tramvai și troleibuz din Cluj, live pe hartă. Alegi linia, vezi stațiile și știi exact unde e autobuzul tău.",
      "Nativ pe iPhone. Rapid, simplu, gândit pentru cum circuli.",
    ],
    finalTitle: "Fii primul care o folosește",
    navContact: "Contact",
    contactCopied: "Email copiat!",
    navToggle: "EN",
    navToggleHref: "/en/",
    footerContact: "Contact",
    footerAppStore: "App Store în curând",
    footerPrivacy: "Confidențialitate",
    footerPrivacyHref: "/privacy/",
    footerCreditPre: "Făcut în Cluj‑Napoca de",
    footerCreditName: "Mihai Crișan",
    privacy: {
      title: "Politica de confidențialitate",
      updated: "Actualizată: 9 iulie 2026",
      sections: [
        {
          h: "Ce colectăm",
          p: "Doar emailul pe care îl introduci în formularul de waitlist și limba paginii (română sau engleză).",
        },
        {
          h: "Cum îl folosim",
          p: "Îți trimitem noutăți despre lansarea Busu. Atât. Fără marketing de la terți, fără spam.",
        },
        {
          h: "Unde e stocat",
          p: "Emailul e stocat securizat în Convex, backend-ul aplicației.",
        },
        {
          h: "Ce nu facem",
          p: "Nu vindem, nu închiriem și nu partajăm emailul tău cu nimeni.",
        },
        {
          h: "Cookie-uri și tracking",
          p: "Pagina nu folosește cookie-uri și nu are analytics.",
        },
        {
          h: "Ștergere",
          p: "Vrei să fii scos de pe listă? Scrie-ne la crisanmihai2004@gmail.com și ștergem emailul imediat.",
        },
      ],
    },
  },
  en: {
    title: "Busu Cluj · every bus in Cluj, live on your map",
    description:
      "See every bus, tram and trolleybus in Cluj‑Napoca live on the map. Real positions, not guesses.",
    label: "Busu Cluj",
    headline: "The Tranzy [bolt] app\nwe should\nhave [bus] got",
    emailPlaceholder: "your email",
    cta: "Join the waitlist",
    joined: "You're on the list! We'll let you know when it drops.",
    already: "You're already on the list, thanks!",
    invalid: "That email doesn't look right.",
    error: "Something went wrong. Try again.",
    laurels: [
      { top: "Powered by", bottom: "Live GTFS data" },
      { top: "Built for", bottom: "Cluj‑Napoca" },
    ],
    statements: [
      "Tranzy's data is great. The app isn't. Busu takes the same live data and makes it actually usable.",
      "Every bus, tram and trolleybus in Cluj, live on the map. Pick your line, see the stops, and know exactly where your bus is.",
      "Native on iPhone. Fast, simple, built for how you ride.",
    ],
    finalTitle: "Be the first to ride with it",
    navContact: "Contact",
    contactCopied: "Email copied!",
    navToggle: "RO",
    navToggleHref: "/",
    footerContact: "Contact",
    footerAppStore: "App Store coming soon",
    footerPrivacy: "Privacy policy",
    footerPrivacyHref: "/en/privacy/",
    footerCreditPre: "Crafted in Cluj‑Napoca by",
    footerCreditName: "Mihai Crișan",
    privacy: {
      title: "Privacy policy",
      updated: "Last updated: July 9, 2026",
      sections: [
        {
          h: "What we collect",
          p: "Only the email you type into the waitlist form and the page language (Romanian or English).",
        },
        {
          h: "How we use it",
          p: "We send you news about the Busu launch. That's it. No third-party marketing, no spam.",
        },
        {
          h: "Where it lives",
          p: "Your email is stored securely in Convex, the app's backend.",
        },
        {
          h: "What we don't do",
          p: "We never sell, rent or share your email with anyone.",
        },
        {
          h: "Cookies and tracking",
          p: "This page uses no cookies and no analytics.",
        },
        {
          h: "Deletion",
          p: "Want off the list? Write to crisanmihai2004@gmail.com and we'll delete your email right away.",
        },
      ],
    },
  },
} as const;

export function t(locale: Locale) {
  return strings[locale];
}
