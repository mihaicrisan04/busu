// What the backend knows about the city it serves, in one place (BUSU-17).
export const CITY = {
  timeZone: "Europe/Bucharest",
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
