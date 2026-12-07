// What the backend knows about the city it serves, in one place (BUSU-17).
export const CITY = {
  name: "Cluj-Napoca",
  shortName: "Cluj",
  timeZone: "Europe/Bucharest",
  siteUrl: "https://busu-cluj.app",
  // CTP Cluj's special terms require this exact notice wherever the data goes
  attribution:
    "Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved.",
  // a service day runs past midnight: night runs at 00:05 belong after 23:30
  serviceDayStart: "03:00",
  // when buses run, on the service day's clock: "00:30" is the night after
  serviceHours: { from: "04:30", to: "00:30" },
  // when buses are always out: an empty vehicles feed then is Tranzy's fault
  busyHours: { from: "06:00", to: "22:00" },
  // Romanian public holidays (Codul muncii, art. 139): fixed dates (MM-DD),
  // and days from Orthodox Easter: Good Friday, Easter, Easter Monday,
  // Pentecost and Whit Monday
  holidays: {
    fixed: [
      "01-01",
      "01-02",
      "01-06",
      "01-07",
      "01-24",
      "05-01",
      "06-01",
      "08-15",
      "11-30",
      "12-01",
      "12-25",
      "12-26",
    ],
    fromOrthodoxEaster: [-2, 0, 1, 49, 50],
  },
};

export const timetableUrl = (routeShortName: string) =>
  `${CITY.siteUrl}/orar/${routeShortName.trim().toLowerCase()}/`;
