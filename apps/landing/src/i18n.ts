export type Locale = "ro" | "en";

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
          body: "Luni–vineri, sâmbătă și duminică, cu următoarea cursă evidențiată. Direct pe ecranul liniei.",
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
        body: "Mod întunecat pentru tot: hartă, orare, ecranul liniei.",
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
      updated: "Actualizată: 13 decembrie 2026",
      intro:
        "Pe scurt: Busu nu are conturi, reclame sau tracking. Locația ta rămâne pe telefon. Aplicația trimite statistici anonime de utilizare și rapoarte de crash, pe care le poți opri dintr-un buton. Dacă îți iei Busu+, plătești la Apple sau Google, iar eu nu văd numele, emailul sau cardul tău. Singurele lucruri care te identifică și pe care le păstrez sunt emailul, dacă intri pe waitlist, și mesajele pe care mi le trimiți.",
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
          p: "Ca să știu ce funcții se folosesc și ce trebuie reparat, aplicația trimite, pe iPhone și pe Android, statistici anonime de utilizare prin PostHog (serverele din UE, Frankfurt) și rapoarte de crash și erori prin Sentry (serverele din UE, Germania). Statisticile spun ce ai deschis în aplicație, de exemplu ce linie sau ce tab, ce număr de linie ai căutat, ce linie ai pus sau ai scos de la favorite, ce setare ai schimbat, câte widgeturi Busu ai pe ecran și de ce fel, dacă Busu e pe ecranul de blocare, dacă ai Busu+, ce plan ai ales și dacă plata a mers. Rapoartele de crash conțin detalii tehnice: modelul telefonului, versiunea sistemului (iOS sau Android) și a aplicației, ce s-a întâmplat înainte de eroare și cât de repede s-a încărcat. Toate poartă doar un identificator aleator al instalării, nu numele, emailul, locația sau adresa ta IP (localizarea după IP e dezactivată), și nu sunt legate de identitatea ta. Aplicația nu trimite nimic până nu alegi, la prima pornire. Le poți opri oricând din Setări → Confidențialitate → „Trimite date anonime de utilizare”; de atunci aplicația nu mai trimite nimic.",
        },
        {
          h: "Locația",
          p: "Dacă îi dai voie, Busu îți folosește locația cât timp o folosești, ca să-ți arate unde ești pe hartă și ce stații și vehicule sunt în jur. Pe iPhone, dacă alegi „Întotdeauna” pentru reminder-ul Vinerea Verde, Busu observă și în fundal când pleci de acasă (detalii mai jos). Locația e procesată pe telefon și nu ajunge la mine. Poți retrage permisiunea oricând din setările telefonului. Harta merge și fără ea.",
        },
        {
          h: "Reminder-ul Vinerea Verde și locația „Întotdeauna” (iPhone)",
          p: "Pe iPhone, dacă pornești reminder-ul Vinerea Verde, poți da opțional acces la locație „Întotdeauna”. Atunci iOS îi spune aplicației locurile în care stai mai mult timp, iar Busu deduce, pe telefon, unde e acasă, ca reminder-ul să vină vinerea dimineața exact când pleci de acasă. Istoricul acestor locuri (ultimele 6 săptămâni) și locația estimată a casei stau doar pe telefon, nu sunt trimise nicăieri și dispar când ștergi aplicația. Fără „Întotdeauna”, reminder-ul vine vinerea la 7:30. Pe Android, reminder-ul vine doar la ora fixă și nu folosește locația în fundal.",
        },
        {
          h: "Notificări",
          p: "Reminder-ul Vinerea Verde e o notificare locală, programată pe telefon, și îl poți opri oricând din setările aplicației. Busu nu-ți trimite mesaje push. Singura excepție e pe iPhone, cât timp e pornit un Live Activity (un autobuz urmărit sau o stație pe ecranul de blocare): iOS îi dă aplicației un token de push pentru el, iar aplicația îl trimite serverului Busu, împreună cu stația sau autobuzul urmărit și identificatorul anonim Busu+ (vezi „Busu+ și achizițiile”). Serverul îl folosește, prin serviciul de push Apple, doar ca să actualizeze minutele de pe ecranul de blocare. Tokenul nu te identifică, iar când Live Activity-ul se termină șterg tot ce a primit serverul pentru el. Pe Android, stația sau autobuzul de pe ecranul de blocare e o notificare pe care aplicația o actualizează de pe telefon.",
        },
        {
          h: "Ce rămâne pe telefon",
          p: "Liniile și stațiile favorite, setările aplicației, widgeturile și orarele descărcate sunt salvate doar pe telefon și se șterg odată cu aplicația. Telefonul ține și o copie a planului tău Busu+ (vezi „Busu+ și achizițiile”). Dacă trimiți date anonime de utilizare, statisticile notează ce linie ai pus sau ai scos de la favorite și ce setare ai schimbat.",
        },
        {
          h: "Ce ajunge la serverul Busu",
          p: "Ca să-ți arate datele live, aplicația și widgeturile ei se conectează la serverul Busu (api.busu-cluj.app), găzduit la Hetzner în Germania, în UE. Cererile conțin doar ce ai deschis sau ce arată un widget (o linie, o stație, un orar), plus un semnal anonim „aplicația e deschisă”, care pornește actualizările live. Aplicația nu trimite locația ta, identificatori de dispozitiv sau alte date despre tine, în afară de ce trimite pentru un Live Activity, descris la Notificări. Ca la orice conexiune la internet, serverul vede adresa IP. N-o salvez în baza de date; poate apărea doar în loguri tehnice temporare, folosite pentru funcționare și securitate.",
        },
        {
          h: "Busu+ și achizițiile",
          p: "Busu+ se cumpără din aplicație, prin App Store sau Google Play. Plătești la Apple sau Google, cu contul tău de acolo și după politicile lor de confidențialitate. Eu nu văd numele, emailul sau cardul tău. Ca să verifice ce ai cumpărat, aplicația folosește RevenueCat, o companie din SUA care se ocupă de aceste date în numele meu, după termenii ei de prelucrare a datelor. Aplicația îi trimite un identificator anonim, creat de RevenueCat pe telefonul tău, chitanțele de cumpărare de la Apple sau Google și câteva date tehnice (platforma, versiunea sistemului și a aplicației, țara magazinului). Ca orice serviciu online, RevenueCat vede și adresa IP. La fiecare cumpărare, reînnoire, anulare, rambursare sau problemă de plată, RevenueCat îi trimite serverului Busu identificatorul anonim, produsul (lunar, anual sau pe viață), magazinul, prețul și moneda, data cumpărării și data expirării. Le păstrez pe serverul din Germania ca să știu ce identificator are Busu+, câte abonamente sunt active și, după cadoul de lansare, cui să-i actualizez în continuare Live Activities pe iPhone. Toate acestea merg și cu datele anonime de utilizare oprite, pentru că fără ele nu ți-aș putea da ce ai cumpărat. RevenueCat trimite și în statisticile PostHog cumpărările, reînnoirile, anulările și rambursările, sub identificatorul anonim RevenueCat, oricum ai setat datele anonime de utilizare. Dacă le ai pornite, aplicația îi dă lui RevenueCat și identificatorul din statistici, ca aceste evenimente să apară lângă restul statisticilor.",
        },
        {
          h: "Harta",
          p: "Pe iPhone, harta e Apple Maps: telefonul descarcă harta direct de la Apple, conform politicii de confidențialitate Apple. Pe Android, harta e Mapbox: telefonul descarcă harta de la Mapbox, care vede adresa IP, date tehnice despre dispozitiv și zona de hartă încărcată. Telemetria Mapbox e dezactivată în aplicație, deci Busu nu trimite locația ta către Mapbox.",
        },
        {
          h: "Waitlist-ul de pe site",
          p: "Dacă intri pe waitlist, păstrez emailul, limba paginii (română sau engleză) și platforma aleasă (iPhone sau Android), pe serverul Busu din Germania. Le folosesc doar ca să te anunț când apare Busu, niciodată pentru marketing de la terți. Emailul de anunț îl trimit prin Resend. Browserul tău reține local că te-ai înscris, ca să nu-ți mai arate formularul. Vrei să fii scos de pe listă? Scrie-mi și șterg emailul imediat.",
        },
        {
          h: "Site-ul",
          p: "busu-cluj.app e găzduit pe Cloudflare, care procesează adresa IP în loguri tehnice ca să livreze pagina. Site-ul nu folosește cookie-uri. Prin Cloudflare Web Analytics număr vizitele anonim: ce pagină ai deschis, de pe ce site ai venit, țara, browserul și tipul de dispozitiv. Cloudflare nu folosește adresa IP ca să te identifice și nu te poate recunoaște de la o vizită la alta. Prin PostHog număr anonim scanările codului QR de pe stickerele Busu și notez doar dacă telefonul e iPhone, Android sau altceva, fără adresa IP. Asistenții AI, ca ChatGPT sau Claude, pot cere orare și sosiri de la serverul Busu (busu-cluj.app/mcp). Prin PostHog număr doar ce asistent s-a conectat și ce fel de răspuns a cerut, de exemplu „sosiri la o stație”, fără textul întrebării și fără adresa IP.",
        },
        {
          h: "Temeiul legal",
          p: "Pentru waitlist și locație, consimțământul tău (art. 6 alin. 1 lit. a GDPR), pe care îl poți retrage oricând: te scoți de pe listă sau retragi permisiunea din setări. Pentru Busu+ și Live Activities, executarea contractului cu tine (art. 6 alin. 1 lit. b): fără datele descrise mai sus nu ți-aș putea da ce ai cumpărat sau ce ai pornit. Pentru conexiunea la server, hărți, găzduirea site-ului și numărarea vizitelor pe el, interesul meu legitim de a-ți livra aplicația și site-ul în siguranță (art. 6 alin. 1 lit. f). Pentru statisticile anonime și rapoartele de crash, interesul meu legitim de a repara și îmbunătăți aplicația (art. 6 alin. 1 lit. f), la care te poți opune oricând din setările aplicației. Evenimentele de plată pe care RevenueCat le trimite în PostHog (cumpărări, reînnoiri, anulări, rambursări) au alt temei: interesul meu legitim de a ști câte abonamente se vând și se anulează (art. 6 alin. 1 lit. f GDPR). Butonul din setări nu le oprește; dacă te opui, scrie-mi cu numărul comenzii.",
        },
        {
          h: "Cu cine lucrez",
          p: "Hetzner Online (serverul, Germania), Cloudflare (site-ul și statisticile lui de vizite), Mapbox (harta pe Android), PostHog (statistici anonime, servere în UE), Sentry (rapoarte de crash, servere în UE), RevenueCat (verificarea achizițiilor Busu+) și Resend (emailurile pe care ți le trimit și cele pe care mi le scrii la mihai@busu-cluj.app). Se ocupă de date doar ca să-și ofere serviciul, după instrucțiunile mele și cu cel puțin aceeași protecție ca cea descrisă aici, conform termenilor lor de prelucrare a datelor. Pe iPhone, harta și Live Activities vin de la Apple, după politica de confidențialitate Apple. Cloudflare, Mapbox, PostHog, Sentry, RevenueCat și Resend sunt companii din SUA. Transferurile de date în SUA se bazează pe EU‑US Data Privacy Framework sau pe clauzele contractuale standard ale Comisiei Europene (art. 46 GDPR); scrie-mi dacă vrei o copie. Plățile pentru Busu+ le încasează Apple și Google, după propriile reguli. Datele despre transport vin de la Tranzy și CTP Cluj‑Napoca, dar lor nu le trimit nimic despre tine.",
        },
        {
          h: "Cât timp păstrez datele",
          p: "Emailul de pe waitlist: până te scoți de pe listă sau până nu mai am nevoie de el pentru anunțurile de lansare. Logurile tehnice ale serverului și ale site-ului: doar pe termen scurt. Statisticile anonime: cel mult 12 luni. Rapoartele de crash: cel mult 90 de zile. Datele despre achizițiile Busu+: cât timp există Busu+, ca să-ți pot da oricând ce ai cumpărat. Ce primește serverul pentru un Live Activity: până se termină. Datele de pe telefon: până le ștergi tu sau ștergi aplicația.",
        },
        {
          h: "Drepturile tale",
          p: "Conform GDPR, poți afla ce date am despre tine, le poți corecta sau șterge, poți cere restricționarea prelucrării, te poți opune, le poți primi într-un format portabil și îți poți retrage consimțământul. Scrie-mi la mihai@busu-cluj.app și îți răspund în cel mult o lună. Pentru datele Busu+, trimite-mi și numărul comenzii de pe chitanța de la Apple sau Google, ca să le pot găsi. Poți depune și o plângere la Autoritatea Națională de Supraveghere a Prelucrării Datelor cu Caracter Personal (ANSPDCP), pe dataprotection.ro.",
        },
        {
          h: "Modificări",
          p: "Dacă schimb ceva important, actualizez pagina asta și data de mai sus. Dacă încep să folosesc datele într-un scop nou, te anunț în aplicație înainte.",
        },
      ],
    },
    terms: {
      title: "Termeni și condiții",
      updated: "În vigoare din: 5 decembrie 2026",
      sections: [
        {
          h: "Despre Busu",
          p: "Busu e o aplicație independentă, făcută de o singură persoană în Cluj‑Napoca. Nu sunt afiliat cu CTP Cluj‑Napoca, cu Primăria Cluj‑Napoca sau cu Tranzy.",
        },
        {
          h: "De unde vin datele",
          p: "Pozițiile vehiculelor vin din platforma oficială de date deschise Tranzy, iar orarele din datele publicate de CTP Cluj‑Napoca. Nu produc datele. Aplicația doar le afișează.",
        },
        {
          h: "Atribuirea datelor",
          p: "Datele despre vehicule, linii și stații sunt date publice deschise oferite de Tranzy AI SRL în parteneriat cu Compania de Transport Public Cluj‑Napoca SA. Busu le folosește conform termenilor Tranzy și nu sugerează vreo asociere oficială sau susținere din partea lor.",
          notice: true,
        },
        {
          h: "Doar cu titlu informativ",
          p: "Datele în timp real și orarele pot fi întârziate, incomplete sau greșite. Nu garantez acuratețea lor. Pentru informații oficiale, verifică sursele CTP Cluj‑Napoca.",
        },
        {
          h: "Ce e gratuit",
          p: "Harta live, sosirile în stații, orarele și favoritele rămân gratuite pentru totdeauna. Căutarea și reminder-ul Vinerea Verde sunt și ele gratuite. Busu nu are conturi de utilizator și nu are reclame.",
        },
        {
          h: "Busu+",
          p: "Busu+ e partea opțională, plătită, pentru ce face Busu în afara aplicației. Acum include widgeturile de pe ecranul principal, Busu pe ecranul de blocare (widgeturi și Live Activities pe iPhone, o notificare live pe Android) și iconițe noi pentru aplicație. Pot adăuga funcții noi în Busu+. Funcțiile Busu+ folosesc aceleași date live și orare de mai sus, deci și ele sunt doar cu titlu informativ.",
        },
        {
          h: "Prețuri și plată",
          p: "La lansare, în România, Busu+ costă 9,99 lei pe lună, 49,99 lei pe an sau 249,99 lei o singură dată, pe viață, cu TVA inclus. Prețul care se aplică, în orice țară, e cel pe care ți-l arată App Store sau Google Play înainte să plătești. Cumperi cu contul tău Apple sau Google, iar plata o încasează Apple sau Google, după termenii lor.",
        },
        {
          h: "Abonamentele se reînnoiesc automat",
          p: "Abonamentul lunar și cel anual se reînnoiesc automat la sfârșitul fiecărei perioade, până le anulezi. Ca să nu se reînnoiască, anulează cu cel puțin 24 de ore înainte de sfârșitul perioadei: din Busu, Setări → Busu+ → Gestionează abonamentul, sau din setările magazinului (pe iPhone, Configurări → numele tău → Abonamente; pe Android, Google Play → profilul tău → Plăți și abonamente → Abonamente). Ștergerea aplicației nu anulează abonamentul. După ce anulezi, ai Busu+ până la sfârșitul perioadei plătite. Dacă îți iei planul pe viață pe Android cât ai un abonament activ în Google Play, Busu îi oprește reînnoirea, dar perioada deja plătită nu se rambursează automat. Poți cere totuși rambursarea, ca mai jos. Pe iPhone, aplicația îți arată de unde oprești reînnoirea. Dacă prețul se schimbă, magazinul te anunță înainte, după regulile lui.",
        },
        {
          h: "Planul pe viață",
          p: "Planul pe viață se plătește o singură dată și ține cât timp Busu funcționează pe platforma pe care l-ai cumpărat. Vine cu iconița aurie și cu tot ce adaug în Busu+.",
        },
        {
          h: "Cadoul de lansare",
          p: "Toată lumea are Busu+ gratuit până pe 8 martie 2027 inclusiv, adică până pe 9 martie la 00:00, ora României, în afară de iconița aurie, care vine doar cu planul pe viață. Cadoul pornește singur, fără card, și nu se transformă în abonament. După această dată, funcțiile Busu+ se opresc pentru cine nu l-a cumpărat, iar partea gratuită rămâne la fel. Dacă te abonezi în timpul cadoului, plata începe din ziua în care te abonezi.",
        },
        {
          h: "Rambursări și dreptul de retragere",
          p: "Plata o încasează Apple sau Google, așa că rambursările trec prin ei, după regulile lor. Pe iPhone, le ceri la reportaproblem.apple.com. Pe Android, le ceri din Google Play în primele 48 de ore de la cumpărare, iar după 48 de ore îmi scrii mie și mă ocup eu. Dreptul de retragere de 14 zile din UE se aplică după regulile magazinului de la care ai cumpărat, iar celelalte drepturi pe care ți le dă legea ca consumator rămân neatinse. Dacă ceva nu merge cu Busu+, scrie-mi și rezolvăm.",
        },
        {
          h: "Busu+ pe alt telefon",
          p: "Busu+ e legat de contul Apple sau Google cu care l-ai cumpărat. Pe un telefon nou, cu același cont, deschide Setări → Busu+ și apasă Restaurează achizițiile, jos pe pagină. În timpul cadoului de lansare, Setări → Busu+ deschide pagina cadoului, așa că apasă întâi Vezi planurile. Busu nu are conturi, așa că o achiziție de pe iPhone nu trece pe Android și nici invers.",
        },
        {
          h: "Pe iPhone: licența Apple",
          p: "Pe iPhone, folosirea aplicației se supune și licenței standard Apple pentru utilizatorul final (Standard EULA, apple.com/legal/internet-services/itunes/dev/stdeula). Acești termeni o completează.",
        },
        {
          h: "Garanții și schimbări",
          p: "În limitele permise de lege, aplicația e oferită „ca atare” și se poate schimba în timp. Partea gratuită se oprește doar dacă închid Busu. Dacă se întâmplă asta, te anunț din timp în aplicație, iar Busu+, inclusiv planul pe viață, ține până atunci. Pentru Busu+ ai drepturile pe care ți le dă legea pentru conținut și servicii digitale plătite. Schimb Busu+ doar cu un motiv întemeiat, de exemplu o schimbare în datele de transport sau în regulile Apple și Google, și fără costuri pentru tine. Dacă o schimbare te dezavantajează mai mult decât minor, te anunț din timp, poți renunța în 30 de zile și te ajut să-ți recuperezi prin Apple sau Google banii pentru perioada nefolosită.",
        },
        {
          h: "Limitarea răspunderii",
          p: "În limitele permise de lege, nu răspund pentru pierderi sau daune rezultate din folosirea aplicației, de exemplu un autobuz pierdut din cauza unor date inexacte.",
        },
        {
          h: "Modificări",
          p: "Pot actualiza acești termeni. Dacă o schimbare te afectează, te anunț în aplicație cu cel puțin 30 de zile înainte, iar până atunci poți anula. Schimbările cerute de lege sau de Apple și Google le aplic de când devin obligatorii. Versiunea curentă e mereu pe această pagină, cu data de mai sus.",
        },
        {
          h: "Legea aplicabilă",
          p: "Acești termeni se supun legii române. Ca consumator, păstrezi protecția pe care ți-o dă legea țării în care locuiești. Dacă ai o nemulțumire, scrie-mi întâi mie. Poți depune și o reclamație la ANPC, pe anpc.ro.",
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
          p: "Orarele sunt cele oficiale publicate de CTP Cluj‑Napoca. Dacă un orar pare greșit, poți verifica și ctpcj.ro, sursa e aceeași. Orarele tuturor liniilor sunt și pe web, la busu-cluj.app/orar.",
        },
        {
          h: "Ce înseamnă „~” și orele gri?",
          p: "La stații, minutele în culoarea liniei sunt live. „~” înseamnă „cam pe la”. Orele gri vin din orar și apar fără „~” doar în prima stație a liniei.",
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
          p: "În fiecare vineri, transportul public din Cluj‑Napoca e gratuit prin programul Vinerea Verde. Busu îți poate aminti vinerea dimineața să lași mașina acasă, la 7:30 sau, pe iPhone cu locația „Întotdeauna”, când pleci de acasă. Poți opri reminder-ul din setările aplicației.",
        },
        {
          h: "Cum țin o stație sau un autobuz pe ecranul de blocare?",
          p: "Când deschizi o stație, următoarele autobuze apar pe ecranul de blocare timp de 30 de minute: pe iPhone și în Dynamic Island, pe Android într-o notificare live. Poți opri asta din Setări → Ecran de blocare. Ca să urmărești un autobuz anume, ține apăsat pe el în listă și alege Urmărește. Minutele se actualizează și cu aplicația închisă. Pe iPhone, dacă n-au mai venit date de câteva minute, vezi ora estimată (~22:58) și când s-a actualizat ultima dată, nu o numărătoare inversă. Ecranul de blocare face parte din Busu+.",
        },
        {
          h: "Ce e Busu+?",
          p: "Cu Busu+ vezi în câte minute vine autobuzul fără să deschizi Busu, pe ecranul principal și pe ecranul de blocare. Primești și iconițe noi pentru aplicație. Pe ecranul principal, Busu+ înseamnă widgeturi. Pe ecranul de blocare, pe iPhone înseamnă widgeturi și Live Activities, inclusiv în Dynamic Island, iar pe Android o notificare live cu stația sau autobuzul urmărit. Găsești Busu+ sus în Setări. Busu+ ține serverele pornite.",
        },
        {
          h: "Ce rămâne gratuit?",
          p: "Harta live, sosirile în stații, orarele și favoritele rămân gratuite pentru totdeauna. Căutarea și reminder-ul Vinerea Verde sunt și ele gratuite.",
        },
        {
          h: "Ce e cadoul de lansare?",
          p: "Până pe 8 martie 2027 inclusiv, toată lumea are Busu+ gratuit, în afară de iconița aurie. N-ai nimic de făcut și nu ți se cere niciun card. După aceea, dacă nu ți-ai luat Busu+, aplicația merge mai departe gratuit, iar widgeturile îți arată că fac parte din Busu+.",
        },
        {
          h: "Cât costă Busu+?",
          p: "La lansare, în România: 9,99 lei pe lună, 49,99 lei pe an sau 249,99 lei o singură dată, pe viață. Planul pe viață vine și cu iconița aurie. Prețul exact îl vezi în aplicație, înainte să plătești.",
        },
        {
          h: "Am schimbat telefonul. Cum îmi recuperez Busu+?",
          p: "Busu+ e legat de contul Apple sau Google cu care l-ai cumpărat. Pe telefonul nou, intră cu același cont, deschide Setări → Busu+ și apasă Restaurează achizițiile, jos pe pagină. În timpul cadoului de lansare, Setări → Busu+ deschide pagina cadoului, așa că apasă întâi Vezi planurile.",
        },
        {
          h: "Dacă iau Busu+ pe iPhone, îl am și pe Android?",
          p: "Nu. Busu n-are conturi, iar fiecare magazin își ține achizițiile, așa că Busu+ cumpărat pe iPhone nu apare pe Android și nici invers.",
        },
        {
          h: "Cum anulez abonamentul?",
          p: "Din Busu, Setări → Busu+ → Gestionează abonamentul, sau din setările magazinului: pe iPhone, Configurări → numele tău → Abonamente → Busu Cluj; pe Android, Google Play → profilul tău → Plăți și abonamente → Abonamente → Busu Cluj. Ștergerea aplicației nu anulează abonamentul. După ce anulezi, ai Busu+ până la sfârșitul perioadei plătite.",
        },
        {
          h: "Cum cer banii înapoi?",
          p: "Pe iPhone, rambursările le face Apple, la reportaproblem.apple.com. Pe Android, ceri banii înapoi din istoricul de comenzi Google Play în primele 48 de ore de la cumpărare, iar după 48 de ore îmi scrii mie și mă ocup eu. Dacă ceva nu merge cu Busu+, scrie-mi și rezolvăm.",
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
      live: "Live",
      promoTitle: "Vezi {n} live pe hartă",
      promoBody: "Unde e acum și în câte minute ajunge în stația ta.",
      promoCta: "Descarcă",
      source:
        "Orar valabil din {date}, preluat de pe ctpcj.ro și actualizat zilnic. Busu nu e aplicația oficială CTP.",
      officialLink: "Pagina oficială a liniei {n}",
      replaced: "Linia {n} a înlocuit liniile {lines} pe {date}.",
      handedOver: "Din {date}, stațiile {stops} sunt pe linia {line}.",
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
      updated: "Last updated: December 13, 2026",
      intro:
        "The short version: Busu has no accounts, no ads and no tracking. Your location stays on your phone. The app sends anonymous usage stats and crash reports, which you can turn off with one switch. If you get Busu+, you pay Apple or Google, and I never see your name, email or card. The only things I keep that identify you are your email, if you join the waitlist, and the messages you send me.",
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
          p: "To learn which features get used and what needs fixing, the app sends anonymous usage stats through PostHog (EU servers, Frankfurt) and crash and error reports through Sentry (EU servers, Germany), on both iPhone and Android. Usage stats say what you opened in the app, for example which line or tab, which line number you searched for, which line you added to or removed from favorites, which setting you changed, how many Busu widgets you have on screen and which kinds, whether Busu is on your lock screen, whether you have Busu+, which plan you picked and whether the payment went through. Crash reports carry technical details: phone model, OS version (iOS or Android) and app version, what happened right before the error and how fast things loaded. They only carry a random install identifier, never your name, email, location or IP address (IP geolocation is turned off), and they aren't linked to who you are. Nothing is sent until you choose, during the first-run setup. Turn them off any time in Settings → Privacy → “Share anonymous usage data”; from then on the app sends nothing.",
        },
        {
          h: "Location",
          p: "If you allow it, Busu uses your location while you're using the app, to show where you are on the map and which stops and vehicles are around you. On iPhone, if you pick “Always” for the Vinerea Verde reminder, Busu also notices in the background when you leave home (details below). Location is processed on your phone and never reaches me. You can revoke the permission any time in your phone's settings. The map works without it.",
        },
        {
          h: "The Vinerea Verde reminder and “Always” location (iPhone)",
          p: "On iPhone, if you turn on the Vinerea Verde reminder, you can optionally grant “Always” location access. iOS then tells the app about places where you spend time, and Busu works out, on your phone, where home is, so the reminder arrives on Friday morning right as you leave home. That history of places (the last 6 weeks) and the estimated home location stay only on your phone, are never sent anywhere, and are deleted when you delete the app. Without “Always”, the reminder arrives on Fridays at 7:30. On Android, the reminder only arrives at the fixed time and doesn't use background location.",
        },
        {
          h: "Notifications",
          p: "The Vinerea Verde reminder is a local notification, scheduled on your phone, and you can turn it off any time in the app's settings. Busu doesn't send you push messages. The one exception is on iPhone, while a Live Activity is running (a bus you follow or a stop on your Lock Screen): iOS gives the app a push token for it, and the app sends it to the Busu server, along with the stop or bus you follow and the anonymous Busu+ ID (see “Busu+ and purchases”). The server uses it, through Apple's push service, only to update the minutes on your Lock Screen. The token doesn't identify you, and when the Live Activity ends I delete everything the server got for it. On Android, the stop or bus on your lock screen is a notification the app updates on your phone.",
        },
        {
          h: "What stays on your phone",
          p: "Favorite lines and stops, app settings, your widgets and downloaded schedules are stored only on your phone, and they're deleted along with the app. Your phone also keeps a copy of your Busu+ plan (see “Busu+ and purchases”). If you share anonymous usage data, the stats note which line you added to or removed from favorites and which setting you changed.",
        },
        {
          h: "What reaches the Busu server",
          p: "To show live data, the app and its widgets connect to the Busu server (api.busu-cluj.app), hosted by Hetzner in Germany, in the EU. Requests only contain what you opened or what a widget shows (a line, a stop, a schedule), plus an anonymous “app is open” signal that starts the live updates. The app doesn't send your location, device identifiers or anything else about you, apart from what it sends for a Live Activity, described under Notifications. As with any internet connection, the server sees your IP address. I don't store it in the database; it may only show up in short-lived technical logs, used to keep things running and secure.",
        },
        {
          h: "Busu+ and purchases",
          p: "You buy Busu+ in the app, through the App Store or Google Play. You pay Apple or Google, with your account there and under their privacy policies. I never see your name, email or card. To check what you bought, the app uses RevenueCat, a US company that handles this data on my behalf, under its data processing terms. The app sends it an anonymous ID, created by RevenueCat on your phone, the purchase receipts from Apple or Google and a few technical details (platform, OS and app version, store country). Like any online service, RevenueCat also sees your IP address. Whenever you buy, renew, cancel, get a refund or hit a billing issue, RevenueCat tells the Busu server the anonymous ID, the product (monthly, yearly or lifetime), the store, the price and currency, and when it was bought and when it expires. I keep this on the server in Germany to know which ID has Busu+, how many subscriptions are active and, after the launch gift, whose Live Activities to keep updating on iPhone. All of this works with anonymous usage data turned off, because without it I couldn't give you what you bought. RevenueCat also sends purchases, renewals, cancellations and refunds to PostHog under the anonymous RevenueCat ID, whatever your anonymous usage data setting. If you have it on, the app also gives RevenueCat your stats ID, so these events show up next to the rest of the stats.",
        },
        {
          h: "The map",
          p: "On iPhone, the map is Apple Maps: your phone loads it straight from Apple, under Apple's privacy policy. On Android, the map is Mapbox: your phone loads it from Mapbox, which sees your IP address, technical device info and the map area being loaded. Mapbox telemetry is disabled in the app, so Busu doesn't send your location to Mapbox.",
        },
        {
          h: "The website waitlist",
          p: "If you join the waitlist, I keep your email, the page language (Romanian or English) and the platform you picked (iPhone or Android), on the Busu server in Germany. I only use them to tell you when Busu launches, never for third-party marketing. The announcement email goes out through Resend. Your browser remembers locally that you joined, so it doesn't show you the form again. Want off the list? Write to me and I'll delete your email right away.",
        },
        {
          h: "The website",
          p: "busu-cluj.app is hosted on Cloudflare, which processes your IP address in technical logs to serve the page. The site uses no cookies. Through Cloudflare Web Analytics I count visits anonymously: which page you opened, which site sent you, your country, browser and device type. Cloudflare doesn't use your IP address to identify you and can't recognise you from one visit to the next. Through PostHog I count scans of the QR code on Busu stickers anonymously, noting only whether the phone is an iPhone, Android or something else, without the IP address. AI assistants like ChatGPT or Claude can ask the Busu server for timetables and arrivals (busu-cluj.app/mcp). Through PostHog I count only which assistant connected and what kind of answer it asked for, like “arrivals at a stop”, without the question itself or the IP address.",
        },
        {
          h: "Legal basis",
          p: "For the waitlist and location, your consent (Art. 6(1)(a) GDPR), which you can withdraw any time: leave the list or revoke the permission in settings. For Busu+ and Live Activities, performing our contract (Art. 6(1)(b)): without the data above I couldn't give you what you bought or what you started. For the server connection, the maps, hosting the website and counting its visits, my legitimate interest in delivering the app and site to you securely (Art. 6(1)(f)). For anonymous usage stats and crash reports, my legitimate interest in fixing and improving the app (Art. 6(1)(f)), which you can object to any time in the app's settings. The purchase events RevenueCat sends to PostHog (purchases, renewals, cancellations, refunds) have a separate basis: my legitimate interest in knowing how many subscriptions sell and get cancelled (Art. 6(1)(f) GDPR). The switch in settings doesn't stop them; to object, write to me with your order number.",
        },
        {
          h: "Who I work with",
          p: "Hetzner Online (the server, Germany), Cloudflare (the website and its visit stats), Mapbox (the map on Android), PostHog (anonymous usage stats, EU servers), Sentry (crash reports, EU servers), RevenueCat (checking Busu+ purchases) and Resend (the emails I send you and the ones you write to mihai@busu-cluj.app). They handle data only to provide their service, on my instructions and with at least the same protection described here, under their data processing terms. On iPhone, the map and Live Activities come from Apple, under Apple's privacy policy. Cloudflare, Mapbox, PostHog, Sentry, RevenueCat and Resend are US companies. Transfers to the US rely on the EU‑US Data Privacy Framework or the European Commission's standard contractual clauses (Art. 46 GDPR); write to me for a copy. Apple and Google take the payments for Busu+, under their own rules. Transit data comes from Tranzy and CTP Cluj‑Napoca, but I never send them anything about you.",
        },
        {
          h: "How long I keep data",
          p: "Waitlist email: until you leave the list or I no longer need it for launch news. Server and website technical logs: only short-term. Anonymous usage stats: at most 12 months. Crash reports: at most 90 days. Busu+ purchase data: for as long as Busu+ exists, so I can always give you what you bought. What the server gets for a Live Activity: until it ends. Data on your phone: until you delete it or delete the app.",
        },
        {
          h: "Your rights",
          p: "Under GDPR, you can ask what data I have about you, have it corrected or deleted, restrict or object to its processing, get it in a portable format, and withdraw your consent. Write to mihai@busu-cluj.app and I'll reply within a month. For Busu+ data, also send me the order number from your Apple or Google receipt, so I can find it. You can also file a complaint with Romania's data protection authority, ANSPDCP (dataprotection.ro).",
        },
        {
          h: "Changes",
          p: "If I change anything important, I'll update this page and the date above. If I start using data for a new purpose, I'll tell you in the app first.",
        },
      ],
    },
    terms: {
      title: "Terms of service",
      updated: "Effective: December 5, 2026",
      sections: [
        {
          h: "About Busu",
          p: "Busu is an independent app, made by one person in Cluj‑Napoca. I'm not affiliated with CTP Cluj‑Napoca, the Cluj‑Napoca City Hall or Tranzy.",
        },
        {
          h: "Where the data comes from",
          p: "Vehicle positions come from the official Tranzy open-data platform, and schedules from the data published by CTP Cluj‑Napoca. I don't produce the data. The app just displays it.",
        },
        {
          h: "Data attribution",
          p: "Vehicle, route and stop data is open public data provided by Tranzy AI SRL in partnership with Compania de Transport Public Cluj‑Napoca SA. Busu uses it under Tranzy's terms and doesn't suggest any official association or endorsement by them.",
          notice: true,
        },
        {
          h: "For information only",
          p: "Real-time data and schedules can be delayed, incomplete or wrong. I can't guarantee their accuracy. For official information, check CTP Cluj‑Napoca's sources.",
        },
        {
          h: "What's free",
          p: "The live map, stop arrivals, timetables and favorites stay free, forever. Search and the Vinerea Verde reminder are free too. Busu has no user accounts and no ads.",
        },
        {
          h: "Busu+",
          p: "Busu+ is the optional, paid part, for what Busu does outside the app. Today it includes Home Screen widgets, Busu on your Lock Screen (widgets and Live Activities on iPhone, a live notification on Android) and new app icons. I may add new features to Busu+. Busu+ features use the same live data and timetables described above, so they're for information only too.",
        },
        {
          h: "Prices and payment",
          p: "At launch, in Romania, Busu+ costs 9.99 RON a month, 49.99 RON a year, or 249.99 RON once, for life, VAT included. The price that applies, in any country, is the one the App Store or Google Play shows you before you pay. You buy with your Apple or Google account, and Apple or Google takes the payment, under their terms.",
        },
        {
          h: "Subscriptions renew automatically",
          p: "The monthly and yearly subscriptions renew automatically at the end of each period, until you cancel. To stop a renewal, cancel at least 24 hours before the period ends: in Busu, Settings → Busu+ → Manage subscription, or in your store's settings (on iPhone, Settings → your name → Subscriptions; on Android, Google Play → your profile → Payments & subscriptions → Subscriptions). Deleting the app doesn't cancel the subscription. After you cancel, you keep Busu+ until the end of the paid period. If you buy Lifetime on Android while a Google Play subscription is active, Busu turns off that subscription's renewal, but the period already paid isn't refunded automatically. You can still ask for a refund, as described below. On iPhone, the app shows you where to turn the renewal off. If the price changes, your store tells you first, under its rules.",
        },
        {
          h: "Lifetime",
          p: "Lifetime is paid once and lasts for as long as Busu runs on the platform you bought it on. It comes with the gold icon and with everything I add to Busu+.",
        },
        {
          h: "The launch gift",
          p: "Everyone has Busu+ free through March 8, 2027, until 00:00 Romanian time on March 9, except the gold icon, which only comes with Lifetime. The gift starts on its own, with no card, and never turns into a subscription. After that date, Busu+ features stop for anyone who hasn't bought it, and the free part stays the same. If you subscribe during the gift, billing starts the day you subscribe.",
        },
        {
          h: "Refunds and the right of withdrawal",
          p: "Apple or Google takes the payment, so refunds go through them, under their rules. On iPhone, request one at reportaproblem.apple.com. On Android, request one through Google Play within 48 hours of buying; after 48 hours, write to me and I'll handle it. The EU 14-day right of withdrawal applies under the rules of the store you bought from, and your other legal rights as a consumer are not affected. If something's wrong with Busu+, write to me and we'll sort it out.",
        },
        {
          h: "Busu+ on another phone",
          p: "Busu+ is tied to the Apple or Google account you bought it with. On a new phone with the same account, open Settings → Busu+ and tap Restore purchases at the bottom. During the launch gift, Settings → Busu+ opens the gift page, so tap See plans first. Busu has no accounts, so a purchase on iPhone doesn't carry over to Android, or the other way around.",
        },
        {
          h: "On iPhone: Apple's license",
          p: "On iPhone, your use of the app is also governed by Apple's Standard End User License Agreement (apple.com/legal/internet-services/itunes/dev/stdeula). These terms add to it.",
        },
        {
          h: "Warranties and changes",
          p: "To the extent the law allows, the app is provided “as is” and may change over time. The free part only stops if I shut Busu down. If that happens, I'll tell you in the app ahead of time, and Busu+, Lifetime included, lasts until then. For Busu+, you have the rights the law gives you for paid digital content and services. I only change Busu+ for a valid reason, like a change in the transit data or in Apple's and Google's rules, and at no cost to you. If a change leaves you more than slightly worse off, I'll tell you ahead of time, you can walk away within 30 days, and I'll help you get the money for the unused period back through Apple or Google.",
        },
        {
          h: "Limitation of liability",
          p: "To the extent the law allows, I'm not liable for losses or damages that come from using the app, for example a bus missed because of inaccurate data.",
        },
        {
          h: "Changes",
          p: "I may update these terms. If a change affects you, I'll tell you in the app at least 30 days ahead, and you can cancel before then. Changes required by law or by Apple and Google apply from when they become mandatory. The current version is always on this page, with the date above.",
        },
        {
          h: "Governing law",
          p: "These terms are governed by Romanian law. As a consumer, you keep the protections of the law where you live. If you have a complaint, write to me first. You can also complain to ANPC, Romania's consumer protection authority, at anpc.ro.",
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
          p: "Schedules are the official ones published by CTP Cluj‑Napoca. If a schedule looks off, you can double-check ctpcj.ro, the source is the same. Every line's timetable is also on the web, at busu-cluj.app/en/timetables.",
        },
        {
          h: "What do “~” and gray times mean?",
          p: "At stops, minutes in the line's color are live. “~” means “about”. Gray times come from the timetable and only drop the “~” at the line's first stop.",
        },
        {
          h: "Where are my favorites stored?",
          p: "Only on your phone, no account needed. If you share anonymous usage data, the stats note which line you added to favorites, but never who you are.",
        },
        {
          h: "What is location used for?",
          p: "To show where you are on the map and which stops and vehicles are around you. On iPhone, if you turn on the Vinerea Verde reminder, you can optionally grant “Always” access so the reminder arrives right as you leave home on Friday morning. Location is processed only on your phone and never reaches me. You can change it any time in your phone's settings.",
        },
        {
          h: "What's the Vinerea Verde reminder?",
          p: "Every Friday, public transport in Cluj‑Napoca is free through the Vinerea Verde (Green Friday) program. Busu can remind you on Friday mornings to leave the car at home, at 7:30 or, on iPhone with “Always” location, as you leave home. You can turn the reminder off in the app's settings.",
        },
        {
          h: "How do I keep a stop or a bus on my Lock Screen?",
          p: "Open a stop and its next buses show up on your Lock Screen for 30 minutes: on iPhone in the Dynamic Island too, on Android in a live notification. You can turn this off in Settings → Lock Screen. To follow one bus, touch and hold it in the list and pick Follow. The minutes keep updating with the app closed. On iPhone, if no new data came in for a few minutes, you see the estimated time (~22:58) and when it last updated, not a countdown. The Lock Screen is part of Busu+.",
        },
        {
          h: "What's Busu+?",
          p: "With Busu+ you see how many minutes until your bus without opening Busu, on your Home Screen and your Lock Screen. You also get new app icons. On the Home Screen, Busu+ means widgets. On the Lock Screen, it means widgets and Live Activities on iPhone, Dynamic Island included, and a live notification with the stop or bus you follow on Android. Busu+ is at the top of Settings. Busu+ keeps the servers running.",
        },
        {
          h: "What stays free?",
          p: "The live map, stop arrivals, timetables and favorites stay free, forever. Search and the Vinerea Verde reminder are free too.",
        },
        {
          h: "What's the launch gift?",
          p: "Through March 8, 2027, everyone has Busu+ for free, except the gold icon. There's nothing to do and no card to add. After that, if you don't have Busu+, the app keeps working for free and the widgets show that they're part of Busu+.",
        },
        {
          h: "How much is Busu+?",
          p: "At launch, in Romania: 9.99 RON a month, 49.99 RON a year, or 249.99 RON once, for life. Lifetime also comes with the gold icon. You see the exact price in the app before you pay.",
        },
        {
          h: "I got a new phone. How do I get Busu+ back?",
          p: "Busu+ is tied to the Apple or Google account you bought it with. On the new phone, sign in with the same account, open Settings → Busu+ and tap Restore purchases at the bottom. During the launch gift, Settings → Busu+ opens the gift page, so tap See plans first.",
        },
        {
          h: "If I buy Busu+ on iPhone, do I get it on Android too?",
          p: "No. Busu has no accounts and each store keeps its own purchases, so Busu+ bought on iPhone doesn't show up on Android, or the other way around.",
        },
        {
          h: "How do I cancel my subscription?",
          p: "In Busu, Settings → Busu+ → Manage subscription, or in your store's settings: on iPhone, Settings → your name → Subscriptions → Busu Cluj; on Android, Google Play → your profile → Payments & subscriptions → Subscriptions → Busu Cluj. Deleting the app doesn't cancel the subscription. After you cancel, you keep Busu+ until the end of the paid period.",
        },
        {
          h: "How do I get a refund?",
          p: "On iPhone, Apple handles refunds at reportaproblem.apple.com. On Android, request one from your Google Play order history within 48 hours of buying; after 48 hours, write to me and I'll handle it. If something's wrong with Busu+, write to me and we'll sort it out.",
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
      live: "Live",
      promoTitle: "See {n} live on the map",
      promoBody:
        "Where it is now and how many minutes until it reaches your stop.",
      promoCta: "Get Busu",
      source:
        "Timetable valid from {date}, taken from ctpcj.ro and refreshed daily. Busu isn't the official CTP app.",
      officialLink: "Official line {n} page",
      replaced: "Line {n} replaced lines {lines} on {date}.",
      handedOver: "Since {date}, the {stops} stops are on line {line}.",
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
export type Page = "android" | "changelog" | "help" | "privacy" | "terms";

export function pagePath(locale: Locale, page?: Page): string {
  const home = locale === "ro" ? "/" : "/en/";
  return page ? `${home}${page}/` : home;
}

// /orar/ and /orar/25/ in Romanian, /en/timetables/... in English
export function timetablePath(locale: Locale, slug?: string): string {
  const base = strings[locale].timetables.indexPath;
  return slug ? `${base}${slug}/` : base;
}
