export type Locale = "ro" | "en";

export const CONTACT_EMAIL = "mihai@busu-cluj.app";
export const INSTAGRAM_URL = "https://www.instagram.com/busucluj/";

export const SITE_URL = new URL("https://busu-cluj.app");

// placeholder until App Store Connect shows the real Apple ID
export const APP_STORE_ID = "6826124052";
export const APP_STORE_URL = `https://apps.apple.com/app/id${APP_STORE_ID}`;
export const PLAY_STORE_URL =
  "https://play.google.com/store/apps/details?id=com.mihaicrisan.busucluj";

// verbatim notice required by the CTP Cluj open-data terms (docs/compliance/tranzy)
export const TRANZY_NOTICE =
  "Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved.";

// [bus] [tram] tokens are swapped for inline SVG glyphs at render time
export const strings = {
  ro: {
    title: "Busu Cluj · autobuzele din Cluj, live pe hartă",
    description:
      "Vezi fiecare autobuz, tramvai și troleibuz din Cluj‑Napoca live pe hartă. Poziții reale, nu estimări.",
    label: "Busu Cluj",
    headline: "Aplicația Tranzy\npe care trebuia s-o primim",
    navDownload: "Descarcă",
    download: "Descarcă pentru iPhone",
    downloadAndroid: "Descarcă pentru Android",
    otherStore: {
      ios: { ask: "Ai iPhone?", link: "Busu e și pe App Store" },
      android: { ask: "Ai Android?", link: "Busu e și pe Google Play" },
    },
    laurels: [
      { top: "Cu date de la", bottom: "Tranzy" },
      { top: "Făcut pentru", bottom: "Cluj‑Napoca" },
    ],
    statements: [
      "Datele Tranzy sunt bune. Aplicația nu. Busu ia aceleași date și le pune într-o formă pe care chiar o poți folosi.",
      "Fiecare autobuz, tramvai și troleibuz din Cluj, live. Alegi linia, vezi stațiile și știi exact unde ți-e autobuzul.",
      "Busu e gratuită. Fără cont, fără reclame.",
    ],
    speed: {
      pre: "Și e rapidă.",
      title: "Super [rapidă]",
      facts: [
        "Live la câteva secunde",
        "Pornește direct pe hartă",
        "Nativă, nu un site deghizat",
      ],
    },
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
          body: "Luni–vineri, sâmbătă și duminică, cu următoarea cursă evidențiată. Direct în foaia liniei.",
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
      routes: {
        title: "Grăbit? Vezi pe unde merge fiecare linie",
        body: "Ești în stație și trebuie să ajungi undeva repede. Atingi liniile care trec pe acolo și vezi dintr-o privire traseul real al fiecăreia, ca să o alegi pe cea care te duce cel mai aproape.",
      },
      favourites: {
        title: "Liniile tale",
        body: "Salvezi o linie cu o stea și o ai mereu sus în Orare, cu următoarea plecare.",
      },
      search: {
        title: "Căutare rapidă",
        body: "Tastezi numărul liniei și gata. Fără tastatură întreagă, fără scroll.",
      },
      tickets: {
        title: "Biletul, la un tap",
        body: "SMS sau 24pay, direct din app. Fără să cauți numărul prin poze vechi.",
      },
      vinereaVerde: {
        title: "Vinerea e pe gratis",
        body: "Vinerea Verde: transportul din Cluj e gratuit. Busu îți dă un reminder vineri dimineața, să lași mașina acasă.",
      },
      dark: {
        title: "Mod întunecat",
        body: "Mod întunecat pentru tot: hartă, orare, foaia liniei.",
      },
    },
    finalTitle: "Ia-o până nu-ți pleacă autobuzul",
    finalMeta: "Gratuită · Fără cont · iOS 18+ · Android 8+",
    androidBadge: "Nou: Busu e și pe Android",
    navContact: "Contact",
    contactCopied: "Email copiat!",
    navToggle: "EN",
    footerContact: "Contact",
    footerPrivacy: "Confidențialitate",
    footerTerms: "Termeni",
    footerHelp: "Ajutor",
    footerChangelog: "Noutăți",
    footerCreditPre: "Făcut în Cluj‑Napoca de",
    footerCreditName: "Mihai Crișan",
    footerData:
      "Date live de la Tranzy și CTP Cluj‑Napoca. Busu nu e afiliată cu Tranzy sau CTP.",
    privacy: {
      title: "Politica de confidențialitate",
      updated: "Actualizată: 10 noiembrie 2026",
      intro:
        "Pe scurt: Busu nu are conturi, reclame sau tracking. Locația ta rămâne pe telefon. Aplicația trimite statistici anonime de utilizare și rapoarte de crash, pe care le poți opri dintr-un buton. Singurul lucru care te identifică și pe care îl păstrez e emailul, dacă intri pe waitlist.",
      sections: [
        {
          h: "Cine sunt",
          p: "Busu Cluj e făcută de mine, Mihai Crișan, persoană fizică din Cluj‑Napoca. Eu sunt operatorul datelor descrise aici. Politica acoperă aplicațiile Busu pentru iPhone și Android și site-ul busu-cluj.app.",
        },
        {
          h: "Fără cont, reclame sau tracking",
          p: "Aplicația nu are conturi, reclame sau trackere și nu te identifică. Nu vând și nu partajez date cu nimeni în scop de marketing. Dacă ai acceptat în setările telefonului să trimiți date de diagnostic dezvoltatorilor, Apple sau Google îmi pot arăta rapoarte anonime de crash.",
        },
        {
          h: "Statistici anonime și rapoarte de crash",
          p: "Ca să știu ce funcții se folosesc și ce trebuie reparat, aplicația trimite, pe iPhone și pe Android, statistici anonime de utilizare prin PostHog (serverele din UE, Frankfurt) și rapoarte de crash și erori prin Sentry (serverele din UE, Germania). Statisticile spun ce ai deschis în aplicație, de exemplu ce linie sau ce tab, ce număr de linie ai căutat, ce linie ai pus sau ai scos de la favorite, ce setare ai schimbat. Rapoartele de crash conțin detalii tehnice: modelul telefonului, versiunea sistemului (iOS sau Android) și a aplicației, ce s-a întâmplat înainte de eroare și cât de repede s-a încărcat. Toate poartă doar un identificator aleator al instalării, nu numele, emailul, locația sau adresa ta IP (localizarea după IP e dezactivată), și nu sunt legate de identitatea ta. Aplicația nu trimite nimic până nu alegi, pe ultimul ecran de la prima pornire. Le poți opri oricând din Setări → Confidențialitate → „Trimite date anonime de utilizare”; de atunci aplicația nu mai trimite nimic.",
        },
        {
          h: "Locația",
          p: "Dacă îi dai voie, Busu îți folosește locația cât timp o folosești, ca să-ți arate unde ești pe hartă și ce stații și vehicule sunt în jur. Locația e procesată pe telefon și nu ajunge la mine. Poți retrage permisiunea oricând din setările telefonului — harta merge și fără ea.",
        },
        {
          h: "Reminder-ul Vinerea Verde și locația „Întotdeauna” (iPhone)",
          p: "Pe iPhone, dacă pornești reminder-ul Vinerea Verde, poți da opțional acces la locație „Întotdeauna”. Atunci iOS îi spune aplicației locurile în care stai mai mult timp, iar Busu deduce, pe telefon, unde e acasă, ca reminder-ul să vină vinerea dimineața exact când pleci de acasă. Istoricul acestor locuri (ultimele 6 săptămâni) și locația estimată a casei stau doar pe telefon, nu sunt trimise nicăieri și dispar când ștergi aplicația. Fără „Întotdeauna”, reminder-ul vine vinerea la 7:30. Pe Android, reminder-ul vine doar la ora fixă și nu folosește locația în fundal.",
        },
        {
          h: "Notificări",
          p: "Reminder-ul e o notificare locală, programată pe telefon, și îl poți opri oricând din setările aplicației. Busu nu-ți trimite mesaje push. Singura excepție e pe iPhone, cât timp ai pornită o Activitate live (un autobuz urmărit sau o stație pe ecranul blocat): iOS îi dă aplicației un token de push pentru ea, aplicația îl trimite serverului Busu, iar serverul îl folosește, prin serviciul de push Apple, doar ca să actualizeze minutele de pe ecranul blocat. Tokenul nu te identifică și îl șterg când Activitatea live se termină.",
        },
        {
          h: "Ce rămâne pe telefon",
          p: "Liniile favorite, setările aplicației și orarele descărcate sunt salvate doar pe telefon și se șterg odată cu aplicația. Dacă trimiți date anonime de utilizare, statisticile notează ce linie ai pus sau ai scos de la favorite și ce setare ai schimbat.",
        },
        {
          h: "Ce ajunge la serverul Busu",
          p: "Ca să-ți arate datele live, aplicația se conectează la serverul Busu (api.busu-cluj.app), găzduit la Hetzner în Germania, în UE. Cererile conțin doar ce ai deschis — o linie, o stație, un orar — plus un semnal anonim „aplicația e deschisă”, care pornește actualizările live. Aplicația nu trimite locația ta, identificatori de dispozitiv sau alte date despre tine, în afară de tokenul unei Activități live, descris la Notificări. Ca la orice conexiune la internet, serverul vede adresa IP. N-o salvez în baza de date; poate apărea doar în loguri tehnice temporare, folosite pentru funcționare și securitate.",
        },
        {
          h: "Harta",
          p: "Pe iPhone, harta e Apple Maps: telefonul descarcă harta direct de la Apple, conform politicii de confidențialitate Apple. Pe Android, harta e Mapbox: telefonul descarcă harta de la Mapbox, care vede adresa IP, date tehnice despre dispozitiv și zona de hartă încărcată. Telemetria Mapbox e dezactivată în aplicație, deci Busu nu trimite locația ta către Mapbox.",
        },
        {
          h: "Waitlist-ul de pe site",
          p: "Dacă intri pe waitlist, păstrez emailul, limba paginii (română sau engleză) și platforma aleasă (iPhone sau Android), pe serverul Busu din Germania. Le folosesc doar ca să te anunț când apare Busu — fără marketing de la terți, fără spam. Emailul de anunț îl trimit prin Resend. Browserul tău reține local că te-ai înscris, ca să nu-ți mai arate formularul. Vrei să fii scos de pe listă? Scrie-mi și șterg emailul imediat.",
        },
        {
          h: "Site-ul",
          p: "busu-cluj.app e găzduit pe Vercel, care procesează adresa IP în loguri tehnice ca să livreze pagina. Site-ul nu folosește cookie-uri. Prin Vercel Web Analytics număr vizitele anonim: ce pagină ai deschis, de pe ce site ai venit, țara, browserul și tipul de dispozitiv. Vercel nu păstrează adresa IP și nu te poate recunoaște de la o zi la alta. Asistenții AI, ca ChatGPT sau Claude, pot cere orare și sosiri de la serverul Busu (busu-cluj.app/mcp). Prin PostHog număr doar ce asistent s-a conectat și ce fel de răspuns a cerut, de exemplu „sosiri la o stație”, fără textul întrebării și fără adresa IP.",
        },
        {
          h: "Temeiul legal",
          p: "Pentru waitlist și locație, consimțământul tău (art. 6 alin. 1 lit. a GDPR), pe care îl poți retrage oricând: te scoți de pe listă sau retragi permisiunea din setări. Pentru conexiunea la server, hărți, găzduirea site-ului și numărarea vizitelor pe el, interesul meu legitim de a-ți livra aplicația și site-ul în siguranță (art. 6 alin. 1 lit. f). Pentru statisticile anonime și rapoartele de crash, interesul meu legitim de a repara și îmbunătăți aplicația (art. 6 alin. 1 lit. f), la care te poți opune oricând din setările aplicației.",
        },
        {
          h: "Cu cine lucrez",
          p: "Hetzner Online (serverul, Germania), Vercel (site-ul și statisticile lui de vizite), Mapbox (harta pe Android), Apple (harta și Activitățile live pe iPhone), PostHog (statistici anonime, servere în UE), Sentry (rapoarte de crash, servere în UE) și Resend (emailurile pe care ți le trimit și cele pe care mi le scrii la mihai@busu-cluj.app). Vercel, Mapbox, PostHog, Sentry și Resend sunt companii din SUA; transferurile de date se fac cu garanțiile cerute de GDPR (EU‑US Data Privacy Framework sau clauze contractuale standard). Datele despre transport vin de la Tranzy și CTP Cluj‑Napoca, dar lor nu le trimit nimic despre tine.",
        },
        {
          h: "Cât timp păstrez datele",
          p: "Emailul de pe waitlist: până te scoți de pe listă sau până nu mai am nevoie de el pentru anunțurile de lansare. Logurile tehnice ale serverului și ale site-ului: doar pe termen scurt. Statisticile anonime: cel mult 12 luni. Rapoartele de crash: cel mult 90 de zile. Datele de pe telefon: până le ștergi tu sau ștergi aplicația.",
        },
        {
          h: "Drepturile tale",
          p: "Conform GDPR, poți afla ce date am despre tine, le poți corecta sau șterge, poți cere restricționarea prelucrării, te poți opune, le poți primi într-un format portabil și îți poți retrage consimțământul. Scrie-mi la mihai@busu-cluj.app și îți răspund în cel mult o lună. Poți depune și o plângere la Autoritatea Națională de Supraveghere a Prelucrării Datelor cu Caracter Personal (ANSPDCP), pe dataprotection.ro.",
        },
        {
          h: "Modificări",
          p: "Dacă schimb ceva important, actualizez pagina asta și data de mai sus.",
        },
      ],
    },
    terms: {
      title: "Termeni și condiții",
      updated: "În vigoare din: 23 octombrie 2026",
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
          h: "Atribuirea datelor",
          p: "Datele despre vehicule, linii și stații sunt date publice deschise oferite de Tranzy AI SRL în parteneriat cu Compania de Transport Public Cluj‑Napoca SA. Busu le folosește conform termenilor Tranzy și nu sugerează vreo asociere oficială sau susținere din partea lor.",
          notice: true,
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
          p: "Întrebări despre acești termeni? Scrie-mi la mihai@busu-cluj.app.",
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
          p: "Orarele sunt cele oficiale publicate de CTP Cluj‑Napoca. Dacă un orar pare greșit, poți verifica și ctpcj.ro — sursa e aceeași. Orarele tuturor liniilor sunt și pe web, la busu-cluj.app/orar.",
        },
        {
          h: "Ce înseamnă „~” și orele gri?",
          p: "Minutele în culoarea liniei sau cu semnul mic de unde lângă ele sunt live, calculate din poziția reală a vehiculului. „~” înseamnă „cam pe la”: ~22:58 e o oră estimată. O oră gri vine din orar. În stația de unde pornește linia e chiar plecarea din orar, așa că apare fără „~”. În celelalte stații e plecarea de la capăt plus drumul estimat până acolo, deci are „~”.",
        },
        {
          h: "Unde sunt salvate favoritele?",
          p: "Doar pe telefonul tău, fără cont. Dacă trimiți date anonime de utilizare, statisticile notează ce linie ai pus la favorite, dar nu și cine ești.",
        },
        {
          h: "La ce folosește locația?",
          p: "Ca să-ți arate unde ești pe hartă și ce stații și vehicule sunt în jur. Pe iPhone, dacă pornești reminder-ul Vinerea Verde, poți da opțional acces „Întotdeauna”, ca reminder-ul să vină exact când pleci de acasă vinerea dimineața. Locația e procesată doar pe telefon și nu ajunge la mine. O poți schimba oricând din setările telefonului.",
        },
        {
          h: "Ce e reminder-ul Vinerea Verde?",
          p: "În fiecare vineri, transportul public din Cluj‑Napoca e gratuit prin programul Vinerea Verde. Busu îți poate aminti vinerea dimineața să lași mașina acasă — la 7:30 sau, pe iPhone cu locația „Întotdeauna”, când pleci de acasă. Poți opri reminder-ul din setările aplicației.",
        },
        {
          h: "Cum țin o stație sau un autobuz pe ecranul blocat?",
          p: "Pe iPhone, apasă clopoțelul de sus în foaia unei stații și următoarele trei linii apar pe ecranul blocat și în Dynamic Island, timp de 30 de minute. Ca să urmărești un autobuz anume, ține apăsat pe el în listă și alege Urmărește. Minutele se actualizează și cu aplicația închisă. Dacă n-au mai venit date de câteva minute, vezi ora estimată (~22:58) și când s-a actualizat ultima dată, nu o numărătoare inversă.",
        },
        {
          h: "Contact",
          p: "N-ai găsit răspunsul? Scrie-mi la mihai@busu-cluj.app și revin cât de repede pot. Noutățile despre Busu și Vinerea Verde le pun pe Instagram, la @busucluj.",
        },
      ],
    },
    changelog: {
      title: "Noutăți",
      intro: "Ce s-a schimbat în fiecare versiune Busu.",
    },
    timetables: {
      indexPath: "/orar/",
      nav: "Orare",
      indexTitle: "Orar autobuze, tramvaie și troleibuze Cluj-Napoca",
      indexDescription:
        "Mersul autobuzelor CTP din Cluj-Napoca, linie cu linie: autobuze, tramvaie, troleibuze și metropolitane, luni–vineri, sâmbătă și duminică.",
      indexLede: "Toate liniile CTP din Cluj, cu orarul complet.",
      searchLabel: "Caută o linie sau o stație",
      searchPlaceholder: "Linie sau stație",
      noMatch: "Nicio linie nu se potrivește.",
      recent: "Văzute recent",
      groups: {
        tram: "Tramvai",
        trolleybus: "Troleibuz",
        bus: "Autobuz",
        metropolitan: "Metropolitane",
        night: "Noapte",
      },
      modes: { tram: "Tramvai", trolleybus: "Troleibuz", bus: "Autobuz" },
      line: "Linia",
      srHeading: "Orar {mode}",
      from: "Din",
      direction: "Direcția",
      days: { lv: "Lun–Vin", s: "Sâmbătă", d: "Duminică" },
      serviceDay: "Ziua",
      noService: {
        lv: "Nu circulă în timpul săptămânii.",
        s: "Nu circulă sâmbăta.",
        d: "Nu circulă duminica.",
      },
      showPast: "Arată plecările trecute",
      inMinutes: "în {n} min",
      now: "acum",
      hidePast: "Ascunde plecările trecute",
      route: "Traseu",
      mapAlt: "Harta traseului liniei {n} din Cluj-Napoca",
      promoTitle: "Vezi {n} live pe hartă",
      promoBody: "Unde e acum și în câte minute ajunge în stația ta.",
      promoCta: "Descarcă",
      source:
        "Orar valabil din {date}, preluat de pe ctpcj.ro și actualizat zilnic. Busu nu e aplicația oficială CTP.",
      officialLink: "Pagina oficială a liniei {n}",
      // search snippets: plain hyphens (typed queries never contain U+2011);
      // lib/seo.ts picks the richest variant that fits Google's widths
      seo: {
        title: "Orar {mode} {n} Cluj: {from} – {to}",
        titleShort: "Orar {mode} {n} Cluj",
        description:
          "Orarul liniei {n} ({mode}) din Cluj-Napoca{route}: plecări din {from} și din {to}. Prima la {first}, ultima la {last}{days}.",
        days: {
          weekend: "; circulă și în weekend",
          saturday: "; circulă și sâmbăta",
          weekdays: "; doar în zilele lucrătoare",
          weekendOnly: "; doar în weekend",
        },
      },
      notFoundTitle: "Pagina nu există",
      notFoundBody:
        "Linkul e greșit sau pagina s-a mutat. Poate cauți orarul unei linii?",
      allLines: "Toate liniile",
    },
    android: {
      title: "Busu Cluj pe Android · autobuzele din Cluj, live pe hartă",
      description:
        "Busu e pe Google Play: fiecare autobuz, tramvai și troleibuz din Cluj‑Napoca, live pe hartă. Gratuită, fără cont.",
      headline: "Busu e [bus]\npe Android [tram]",
      sub: "Aceeași hartă live, cu fiecare autobuz, tramvai și troleibuz din Cluj. Gratuită și fără cont, direct din Google Play.",
      finalMeta: "Gratuită · Fără cont · Android 8+",
    },
  },
  en: {
    title: "Busu Cluj · every bus in Cluj, live on your map",
    description:
      "See every bus, tram and trolleybus in Cluj‑Napoca live on the map. Real positions, not guesses.",
    label: "Busu Cluj",
    headline: "The Tranzy app\nwe should've had",
    navDownload: "Download",
    download: "Download for iPhone",
    downloadAndroid: "Download for Android",
    otherStore: {
      ios: { ask: "On iPhone?", link: "Busu's on the App Store too" },
      android: { ask: "On Android?", link: "Busu's on Google Play too" },
    },
    laurels: [
      { top: "Powered by", bottom: "Tranzy" },
      { top: "Built for", bottom: "Cluj‑Napoca" },
    ],
    statements: [
      "Tranzy's data is great. The app isn't. Busu takes the same data and puts it in a form you can actually use.",
      "Every bus, tram and trolleybus in Cluj, live. Pick your line, see the stops, and know exactly where your bus is.",
      "Busu is free. No account, no ads.",
    ],
    speed: {
      pre: "Oh, and it's fast.",
      title: "Fast as [f*ck]",
      facts: [
        "Live every few seconds",
        "Opens straight to the map",
        "Native, not a website in a trench coat",
      ],
    },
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
          body: "Weekdays, Saturday and Sunday, with the next departure highlighted. Right inside the line sheet.",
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
      routes: {
        title: "In a rush? See where every line goes",
        body: "You're at the stop and need to get somewhere fast. Tap the lines that pass through and see each one's real route at a glance, so you pick the one that gets you closest.",
      },
      favourites: {
        title: "Your lines",
        body: "Star a line and it stays at the top of Schedules, next departure included.",
      },
      search: {
        title: "Quick search",
        body: "Type the line number and you're there. No full keyboard, no scrolling.",
      },
      tickets: {
        title: "Your ticket, one tap away",
        body: "SMS or 24pay, straight from the app. No digging for the number in old screenshots.",
      },
      vinereaVerde: {
        title: "Fridays are free",
        body: "Vinerea Verde: public transport in Cluj is free on Fridays. Busu nudges you Friday morning to leave the car at home.",
      },
      dark: {
        title: "Dark mode",
        body: "Dark mode for everything: map, schedules, line sheet.",
      },
    },
    finalTitle: "Get it before your bus leaves",
    finalMeta: "Free · No account · iOS 18+ · Android 8+",
    androidBadge: "New: Busu is on Android",
    navContact: "Contact",
    contactCopied: "Email copied!",
    navToggle: "RO",
    footerContact: "Contact",
    footerPrivacy: "Privacy policy",
    footerTerms: "Terms",
    footerHelp: "Help",
    footerChangelog: "What's new",
    footerCreditPre: "Crafted in Cluj‑Napoca by",
    footerCreditName: "Mihai Crișan",
    footerData:
      "Live data from Tranzy and CTP Cluj‑Napoca. Busu isn't affiliated with Tranzy or CTP.",
    privacy: {
      title: "Privacy policy",
      updated: "Last updated: November 10, 2026",
      intro:
        "The short version: Busu has no accounts, no ads and no tracking. Your location stays on your phone. The app sends anonymous usage stats and crash reports, which you can turn off with one switch. The only thing I keep that identifies you is your email, if you join the waitlist.",
      sections: [
        {
          h: "Who I am",
          p: "Busu Cluj is made by me, Mihai Crișan, an individual based in Cluj‑Napoca, Romania. I'm the controller of the data described here. This policy covers the Busu apps for iPhone and Android and the busu-cluj.app website.",
        },
        {
          h: "No accounts, ads or tracking",
          p: "The app has no accounts, ads or trackers, and it doesn't identify you. I never sell data or share it with anyone for marketing. If you've agreed in your phone's settings to share diagnostics with developers, Apple or Google may show me anonymous crash reports.",
        },
        {
          h: "Anonymous usage stats and crash reports",
          p: "To learn which features get used and what needs fixing, the app sends anonymous usage stats through PostHog (EU servers, Frankfurt) and crash and error reports through Sentry (EU servers, Germany), on both iPhone and Android. Usage stats say what you opened in the app, for example which line or tab, which line number you searched for, which line you added to or removed from favourites, which setting you changed. Crash reports carry technical details: phone model, OS version (iOS or Android) and app version, what happened right before the error and how fast things loaded. They only carry a random install identifier, never your name, email, location or IP address (IP geolocation is turned off), and they aren't linked to who you are. Nothing is sent until you choose, on the last screen of the first-run setup. Turn them off any time in Settings → Privacy → “Share anonymous usage data”; from then on the app sends nothing.",
        },
        {
          h: "Location",
          p: "If you allow it, Busu uses your location while you're using the app, to show where you are on the map and which stops and vehicles are around you. Location is processed on your phone and never reaches me. You can revoke the permission any time in your phone's settings — the map works without it.",
        },
        {
          h: "The Vinerea Verde reminder and “Always” location (iPhone)",
          p: "On iPhone, if you turn on the Vinerea Verde reminder, you can optionally grant “Always” location access. iOS then tells the app about places where you spend time, and Busu works out, on your phone, where home is, so the reminder arrives on Friday morning right as you leave home. That history of places (the last 6 weeks) and the estimated home location stay only on your phone, are never sent anywhere, and are deleted when you delete the app. Without “Always”, the reminder arrives on Fridays at 7:30. On Android, the reminder only arrives at the fixed time and doesn't use background location.",
        },
        {
          h: "Notifications",
          p: "The reminder is a local notification, scheduled on your phone, and you can turn it off any time in the app's settings. Busu doesn't send you push messages. The one exception is on iPhone, while a Live Activity is running (a bus you follow or a stop on your Lock Screen): iOS gives the app a push token for it, the app sends it to the Busu server, and the server uses it, through Apple's push service, only to update the minutes on your Lock Screen. The token doesn't identify you, and I delete it when the Live Activity ends.",
        },
        {
          h: "What stays on your phone",
          p: "Favourite lines, app settings and downloaded schedules are stored only on your phone, and they're deleted along with the app. If you share anonymous usage data, the stats note which line you added to or removed from favourites and which setting you changed.",
        },
        {
          h: "What reaches the Busu server",
          p: "To show live data, the app connects to the Busu server (api.busu-cluj.app), hosted by Hetzner in Germany, in the EU. Requests only contain what you opened — a line, a stop, a schedule — plus an anonymous “app is open” signal that starts the live updates. The app doesn't send your location, device identifiers or anything else about you, apart from a Live Activity's token, described under Notifications. As with any internet connection, the server sees your IP address. I don't store it in the database; it may only show up in short-lived technical logs, used to keep things running and secure.",
        },
        {
          h: "The map",
          p: "On iPhone, the map is Apple Maps: your phone loads it straight from Apple, under Apple's privacy policy. On Android, the map is Mapbox: your phone loads it from Mapbox, which sees your IP address, technical device info and the map area being loaded. Mapbox telemetry is disabled in the app, so Busu doesn't send your location to Mapbox.",
        },
        {
          h: "The website waitlist",
          p: "If you join the waitlist, I keep your email, the page language (Romanian or English) and the platform you picked (iPhone or Android), on the Busu server in Germany. I only use them to tell you when Busu launches — no third-party marketing, no spam. The announcement email goes out through Resend. Your browser remembers locally that you joined, so it doesn't show you the form again. Want off the list? Write to me and I'll delete your email right away.",
        },
        {
          h: "The website",
          p: "busu-cluj.app is hosted on Vercel, which processes your IP address in technical logs to serve the page. The site uses no cookies. Through Vercel Web Analytics I count visits anonymously: which page you opened, which site sent you, your country, browser and device type. Vercel doesn't keep your IP address and can't recognise you from one day to the next. AI assistants like ChatGPT or Claude can ask the Busu server for timetables and arrivals (busu-cluj.app/mcp). Through PostHog I count only which assistant connected and what kind of answer it asked for, like “arrivals at a stop”, without the question itself or the IP address.",
        },
        {
          h: "Legal basis",
          p: "For the waitlist and location, your consent (Art. 6(1)(a) GDPR), which you can withdraw any time: leave the list or revoke the permission in settings. For the server connection, the maps, hosting the website and counting its visits, my legitimate interest in delivering the app and site to you securely (Art. 6(1)(f)). For anonymous usage stats and crash reports, my legitimate interest in fixing and improving the app (Art. 6(1)(f)), which you can object to any time in the app's settings.",
        },
        {
          h: "Who I work with",
          p: "Hetzner Online (the server, Germany), Vercel (the website and its visit stats), Mapbox (the map on Android), Apple (the map and Live Activities on iPhone), PostHog (anonymous usage stats, EU servers), Sentry (crash reports, EU servers) and Resend (the emails I send you and the ones you write to mihai@busu-cluj.app). Vercel, Mapbox, PostHog, Sentry and Resend are US companies; data transfers rely on the safeguards GDPR requires (the EU‑US Data Privacy Framework or standard contractual clauses). Transit data comes from Tranzy and CTP Cluj‑Napoca, but I never send them anything about you.",
        },
        {
          h: "How long I keep data",
          p: "Waitlist email: until you leave the list or I no longer need it for launch news. Server and website technical logs: only short-term. Anonymous usage stats: at most 12 months. Crash reports: at most 90 days. Data on your phone: until you delete it or delete the app.",
        },
        {
          h: "Your rights",
          p: "Under GDPR, you can ask what data I have about you, have it corrected or deleted, restrict or object to its processing, get it in a portable format, and withdraw your consent. Write to mihai@busu-cluj.app and I'll reply within a month. You can also file a complaint with Romania's data protection authority, ANSPDCP (dataprotection.ro).",
        },
        {
          h: "Changes",
          p: "If I change anything important, I'll update this page and the date above.",
        },
      ],
    },
    terms: {
      title: "Terms of service",
      updated: "Effective: October 23, 2026",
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
          h: "Data attribution",
          p: "Vehicle, route and stop data is open public data provided by Tranzy AI SRL in partnership with Compania de Transport Public Cluj‑Napoca SA. Busu uses it under Tranzy's terms and doesn't suggest any official association or endorsement by them.",
          notice: true,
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
          p: "Questions about these terms? Write to mihai@busu-cluj.app.",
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
          p: "Schedules are the official ones published by CTP Cluj‑Napoca. If a schedule looks off, you can double-check ctpcj.ro — the source is the same. Every line's timetable is also on the web, at busu-cluj.app/en/timetables.",
        },
        {
          h: "What do “~” and gray times mean?",
          p: "Minutes in the line's color or with the small wave mark next to them are live, worked out from where the vehicle actually is. “~” means “about”: ~22:58 is an estimated time. A gray time comes from the timetable. At the stop where the line starts, it's the published departure itself, so it shows without “~”. At every other stop it's the departure from the terminal plus the estimated ride there, so it gets a “~”.",
        },
        {
          h: "Where are my favourites stored?",
          p: "Only on your phone, no account needed. If you share anonymous usage data, the stats note which line you favourited, but never who you are.",
        },
        {
          h: "What is location used for?",
          p: "To show where you are on the map and which stops and vehicles are around you. On iPhone, if you turn on the Vinerea Verde reminder, you can optionally grant “Always” access so the reminder arrives right as you leave home on Friday morning. Location is processed only on your phone and never reaches me. You can change it any time in your phone's settings.",
        },
        {
          h: "What's the Vinerea Verde reminder?",
          p: "Every Friday, public transport in Cluj‑Napoca is free through the Vinerea Verde (Green Friday) program. Busu can remind you on Friday mornings to leave the car at home — at 7:30 or, on iPhone with “Always” location, as you leave home. You can turn the reminder off in the app's settings.",
        },
        {
          h: "How do I keep a stop or a bus on my Lock Screen?",
          p: "On iPhone, tap the bell at the top of a stop's sheet and its next three lines show on your Lock Screen and in the Dynamic Island for 30 minutes. To follow one bus, touch and hold it in the list and pick Follow. The minutes keep updating with the app closed. If no new data came in for a few minutes, you see the estimated time (~22:58) and when it last updated, not a countdown.",
        },
        {
          h: "Contact",
          p: "Didn't find your answer? Write to mihai@busu-cluj.app and I'll get back to you as soon as I can. I post updates about Busu and Vinerea Verde on Instagram, at @busucluj.",
        },
      ],
    },
    changelog: {
      title: "What's new",
      intro: "What changed in each version of Busu.",
    },
    timetables: {
      indexPath: "/en/timetables/",
      nav: "Timetables",
      indexTitle: "Cluj-Napoca bus, tram and trolleybus timetables",
      indexDescription:
        "Every CTP line in Cluj-Napoca, one timetable each: buses, trams, trolleybuses and metropolitan lines, on weekdays, Saturdays and Sundays.",
      indexLede: "Every CTP line in Cluj, with its full timetable.",
      searchLabel: "Search a line or a stop",
      searchPlaceholder: "Line or stop",
      noMatch: "No line matches.",
      recent: "Recently viewed",
      groups: {
        tram: "Tram",
        trolleybus: "Trolleybus",
        bus: "Bus",
        metropolitan: "Metropolitan",
        night: "Night",
      },
      modes: { tram: "Tram", trolleybus: "Trolleybus", bus: "Bus" },
      line: "Line",
      srHeading: "Timetable for {mode}",
      from: "From",
      direction: "Direction",
      days: { lv: "Mon–Fri", s: "Saturday", d: "Sunday" },
      serviceDay: "Day",
      noService: {
        lv: "No service on weekdays.",
        s: "No service on Saturdays.",
        d: "No service on Sundays.",
      },
      showPast: "Show earlier departures",
      inMinutes: "in {n} min",
      now: "now",
      hidePast: "Hide earlier departures",
      route: "Route",
      mapAlt: "Route map of line {n} in Cluj-Napoca",
      promoTitle: "See {n} live on the map",
      promoBody:
        "Where it is now and how many minutes until it reaches your stop.",
      promoCta: "Get Busu",
      source:
        "Timetable valid from {date}, taken from ctpcj.ro and refreshed daily. Busu isn't the official CTP app.",
      officialLink: "Official line {n} page",
      seo: {
        title: "{mode} {n} Cluj timetable: {from} – {to}",
        titleShort: "{mode} {n} Cluj timetable",
        description:
          "Line {n} ({mode}) timetable in Cluj-Napoca{route}: departures from {from} and {to}. First at {first}, last at {last}{days}.",
        days: {
          weekend: "; also runs at weekends",
          saturday: "; also runs on Saturdays",
          weekdays: "; weekdays only",
          weekendOnly: "; weekends only",
        },
      },
      notFoundTitle: "Page not found",
      notFoundBody:
        "The link is wrong or the page has moved. Looking for a line's timetable?",
      allLines: "All lines",
    },
    android: {
      title: "Busu Cluj for Android · every bus in Cluj, live on your map",
      description:
        "Busu is on Google Play: every bus, tram and trolleybus in Cluj‑Napoca, live on the map. Free, no account.",
      headline: "Busu is [bus]\non Android [tram]",
      sub: "The same live map, with every bus, tram and trolleybus in Cluj. Free, no account, right on Google Play.",
      finalMeta: "Free · No account · Android 8+",
    },
  },
} as const;

// fills {name} placeholders in a template string
export function fill(
  template: string,
  values: Record<string, string | number>,
): string {
  return template.replace(/\{(\w+)\}/g, (_, key) => String(values[key] ?? ""));
}

export function t(locale: Locale) {
  return strings[locale];
}

export const otherLocale = (locale: Locale): Locale =>
  locale === "ro" ? "en" : "ro";

// / and /privacy/ in Romanian, /en/ and /en/privacy/ in English
type Page = "android" | "changelog" | "help" | "privacy" | "terms";

export function pagePath(locale: Locale, page?: Page): string {
  const home = locale === "ro" ? "/" : "/en/";
  return page ? `${home}${page}/` : home;
}

// /orar/ and /orar/25/ in Romanian, /en/timetables/... in English
export function timetablePath(locale: Locale, slug?: string): string {
  const base = strings[locale].timetables.indexPath;
  return slug ? `${base}${slug}/` : base;
}
