# Tranzy / CTP Cluj open-data evidence

Retrieved: **2026-10-23**, approximately 10:43-10:46 Europe/Bucharest, using Mihai's existing authenticated Dia session and Codex Computer Use. Both terms pages say **Last updated March, 2023**.

## Sources and saved evidence

- General portal terms: https://apps.tranzy.ai/accounts/terms-and-conditions — `portal-terms.pdf` (6 pages), saved through Cmd+P → Save as PDF. Substantive terms are on pages 1-5; page 6 contains navigation.
- CTP agency terms: https://apps.tranzy.ai/accounts/terms-and-conditions/ctp-cluj — `ctp-cluj-agency-terms.pdf` (3 pages), saved through Cmd+P → Save as PDF. Substantive terms are on pages 1-2; page 3 contains navigation.
- Account application/key page: https://apps.tranzy.ai/accounts/my-app-description/SGcGV5oXN2d5 — `assets/compliance/tranzy/account-key-page.png` (iCloud, not in git). Shows signed-in Mihai C., application **Busu Cluj**, agency **CTP Cluj**, and existing key records **convex-prod** (created Fri Sep 11 2026) and **convex-dev** (created Thu Nov 06 2025). Each record shows Restrictions None, quota 5000/day, and 5 requests/second. The UI does not display the secret key values on this page. The final file was converted to actual PNG, reopened, and visually checked: **no key value is visible**; no redaction was necessary.

No settings or keys were changed; nothing was generated/deleted or newly accepted; no credentials were typed. The bare apps.tranzy.ai root redirects to a different Fleet login, while the Open Data account route above is authenticated. Existing key issuance and applicable published terms are evidenced; this does not establish a historical acceptance timestamp or an Apple approval decision.

## (a) Third-party software and commercial use

General terms, **Open Public Data of TRANZY AI** (PDF page 1):

> Tranzy AI processes and makes Open Public Data available to the public for the benefit of citizens and those who want to develop their own services and software products related to urban mobility. We encourage software developers to use these resources to present information about public transport services in innovative ways that increase the efficiency and accessibility of services offered by public transport operators and beyond.

General terms, **Rights** (PDF page 3):

> to process the information, for example by aggregating it with other data sets;

> to use, access, download, copy, distribute, publish, transmit, modify, adapt and in any form exploit the information for commercial and non-commercial purposes for the development of your own services and software products.

CTP terms, **Licensor** (PDF page 1):

> The licensor of the data sets covered by the Special Terms and Conditions is Tranzy AI SRL in partnership with Compania de Transport Public Cluj-Napoca SA.

CTP terms, **Applicability** (PDF page 2):

> The Special Terms and Conditions apply exclusively to the following datasets:

- Vehicles
- Routes
- Stations

CTP terms, following **Obligations** (PDF page 2):

> All other provisions of the General Terms and Conditions for Open Public Data remain unchanged and are applicable as such.

**Reading:** Third-party transport apps and commercial software are expressly allowed, subject to the licence conditions. No free-only, advertising-only, or paid-Pro prohibition appears in either terms page. The CTP page incorporates the general commercial-use grant; it does not separately mention App Store distribution or subscriptions.

## (b) Attribution: YES, with exact wording and visible logos

CTP terms, **Obligations** (PDF page 2):

> With respect to the data sets expressly mentioned in the Special Terms and Conditions, as a Licensee you are obliged to:

> acknowledge the source of the information by including the following copyright notice "Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved.";

> ensure the visibility of the Licensor's logos (link logo).

The required CTP notice is therefore:

**Copyright © Romania, 2023, Tranzy AI SRL & Compania de Transport Public Cluj-Napoca SA. All rights reserved.**

General terms, **Obligations** (PDF page 3), for comparison:

> to acknowledge the source of the information by including the following copyright notice "Copyright © Romania, 2023, Tranzy AI SRL Public Open Data Service. All rights reserved.", where possible;

> to ensure the visibility of the Licensor's logo (link logo) where possible;

**Where:** Neither page specifies an exact screen, footer, minimum size, or placement. CTP's special obligations omit the general terms' “where possible” qualifier. A visible in-app data-source/attribution area containing the exact CTP notice and both licensors' logos is a practical implementation proposal, not a prescribed placement quoted from the terms. Do not assume App Store review notes alone satisfy an obligation to make logos visible. The text literally says “(link logo)”; no actual logo-download link was exposed in the inspected page, so this evidence does not establish approved logo assets or usage specifications.

## (c) Rate limits

General terms, **Obligations** (PDF page 3):

> to limit traffic requests according to the specifications of each dataset. The Licensor reserves the right to terminate or limit your access if it considers that the service is affected by you exceeding the traffic limit;

Neither terms page states a numeric limit. The authenticated CTP key page supplies the current observed limits, independently for both displayed key records:

- **Quota per day:** 5000 (observed usage: convex-prod 463/5000; convex-dev 441/5000).
- **Rate:** “5 requests per second”.

These are account-page observations on the retrieval date, not a guarantee of future quotas. At one request every 15 seconds continuously, one endpoint alone would require 5760 requests/day, above 5000; budget sync traffic across endpoints accordingly. Do not infer permission to combine keys to evade quotas.

## (d) CTP name, logo, trademarks, and official status

General terms, **Obligations** (PDF page 3):

> to ensure that the way the information is used does not suggest official status or a privileged relationship with a public entity;

General terms, **Limitations** (PDF page 4), following “This license does not allow you:”:

> the use of any intellectual property rights, including patents and trademarks;

General terms, **Exceptions** (PDF page 4), following “This License is not applicable to:”:

> signs, logos or marks belonging to public institutions unless they are incorporated in a document or database;

CTP terms, **Disclaimer** (PDF page 1):

> Use of the Licensor's Open Public Data services does not grant you the right to use the Information in any way that suggests an official position of the Licensor or the Licensor's endorsement of you and your use of the Information.

**Reading:** There is no separate clause expressly banning factual mention of the CTP name. The required copyright notice itself includes its full name. There is no general licence to use CTP branding as Busu's icon, app identity, or endorsement. The specific CTP obligation to display licensors' logos coexists with the general trademark/public-institution-mark exclusions. Treat required source attribution separately from promotional branding; approved logo assets and the scope of permitted attribution use remain a point to clarify with Tranzy if needed.

## Other material conditions for a free app / later paid Pro tier

General terms, **Use of information under this licence** (PDF page 2):

> The Licensor grants you a non-exclusive, royalty-free, non-transferable, perpetual license to any intellectual property in the territory of Romania and the Republic of Moldova, and use of the information may be made only in accordance with these terms and conditions. For clarity, the license does not grant the user any intellectual property rights in the Data Sets or the Platform;

**Territory:** The grant expressly names Romania and the Republic of Moldova. It does not explain whether worldwide App Store availability or access by travellers outside those territories is covered. Do not describe this as an unqualified worldwide licence; clarify before relying on worldwide distribution.

General terms, **Use of information under this licence** (PDF page 3):

> The license is active from the date of access to the Open Public Data and will expire upon termination of the service by the Licensor or in the event that we find that you have violated the terms and conditions of use of the license.

General terms, **General Terms and Conditions on Open Public Data** (PDF page 2):

> This set of terms and conditions relates to the Licence on Open Public Data of TRANZY AI as Licensor and may at any time be revised by the Licensor without notice to users. In the event of a licence amendment, the new version will be available on the website www.tranzy.ai. You acknowledge and agree that if you use Open Public Data of TRANZY AI after a change has been made to the license, TRANZY AI will treat your continued use of the services as acceptance of that change and the additional terms and conditions.

General terms, **Limitations** (PDF page 4):

> the use of content and/or data transfer tools and programs, including trawling, data mining and screen scraping in connection with the tranzy.ai domain. The exception is when the Licensor gives you permission under a license agreement.

CTP terms, **Warranties** (PDF page 2):

> The Licensor does not warrant uninterrupted provision of data or continuous availability of Open Public Data services.

**Assessment:** A paid Pro tier is not itself prohibited: commercial exploitation is expressly permitted. The concrete conditions to address are exact attribution plus visible logos, no implication of official endorsement, numeric request budgets, and the territorial ambiguity. Service availability is not guaranteed, access/licence can end, and terms may change without notice, which matters when promising paid live-data features. Use the authorised Open Data API rather than assuming the licence permits website scraping. The two saved terms and existing CTP key records support the data-use permission evidence requested for guideline 5.2.2, subject to these conditions; they do not prove the app already implements them.

## Verification

- Both saved PDFs were reopened through PDF text extraction and every rendered page was visually inspected. The complete quoted substantive clauses are present and readable; browser navigation/trailing mostly blank pages were retained as printed.
- Final account-key-page.png is actual PNG (4146 × 2278) and was reopened and visually inspected after saving. No API key secret appears.
- No commit was made.
