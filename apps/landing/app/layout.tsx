import type { Metadata } from "next";
import "./globals.css";

export const metadata: Metadata = {
  title: "Busu Cluj — real-time public transport in Cluj-Napoca",
  description:
    "Live bus, tram and trolleybus tracking for Cluj-Napoca. See where your ride actually is.",
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
