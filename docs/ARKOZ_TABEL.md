# Attendra Arkoz

Separate customer checkout on `codex/arkoz`, based on main `2905751`.
The original main checkout and its live customer installation are unchanged.
This is a source copy, not a copy/backup of customer databases, photos or credentials.

## Tabel contract

The Arkoz page requests `mode=ARKOZ` for both the table and Excel download.
STANDARD and MCG API/export behavior remains available unchanged.
Login/navigation and the browser title show `Attendra`; the customer variant remains Arkoz.
All user-facing report titles, notifications, Excel filenames and print headers
now use neutral `Tabel` / `Attendra` wording. The internal calculation-mode API
and isolated Docker identities remain compatible. Synthetic demo email/type codes
were also renamed without changing their IDs or associated attendance/leave data.

Excel follows the user-provided draft: sheet `00`, two header rows, merged
identity/total headers, S/S, İşçi nömrəsi, Soyadı, Adı, Atasının adı,
Struktur bölməsi, Vəzifəsi, Ayın günləri, Cəmi gün, Cəmi saat.
Days follow the selected calendar month (28–31). Identity uses the HR employee
code, never the database PK, FIN or terminal number. Department names are read
with the current tenant filter. Existing area/department/position/search filters
are shared by screen and download.

Daily work is numeric decimal hours (8, 8.5, etc.), not MCG day markers or Excel
time fractions. The Azerbaijani UI displays a decimal comma; Excel uses its local
number settings. Existing minute-based MCG worked-time projection is reused;
no fixed eight-hour day is introduced. Work on a scheduled rest day remains
numeric when positive. Cəmi gün counts positive numeric work dates; Cəmi saat
uses existing exact minute totals, with overtime already included once.

Codes: m = Məzuniyyət, x = Xəstəlik, ic = İcazə, i = İstirahət,
b = Bayram, e = Ezamiyyət. Approved SICK or short-name x types map to x;
BUSINESS/BUSINESS_TRIP or short-name e types map to e; other approved leave maps
to m. This does not rewrite stored leave types. Active/approved full-day
permissions display ic; hourly permissions keep existing work-time handling.
Active applicable holidays display b. Approved leave precedes holiday/permission,
which precede ordinary attendance. Codes do not add workdays/hours.
Future working dates remain zero; configured rest dates display i.

The export uses the draft's Times New Roman 12 font, white bold headers, borders,
column order and legend. It includes frozen identity/header panes, landscape A3
printing, repeating headers and month/year print header. Terminated names stay red.
No source-template employee data is copied into the repository.

## Independent runtime

Compose project name is `attendra-arkoz`; containers use `arkoz_` names. Its named
database/photo volumes belong to that separate project. Default local ports:
frontend 3010, backend 8090, ISAPI 8091, PostgreSQL 5440, pgAdmin 5060.
Vite development uses 5174 and proxies to backend 8090.
Create new installation-specific credentials from `.env.example` before startup;
do not reuse the original customer runtime, volumes or `.env`.
The existing installation is not redeployed by these source changes.

## Verification

624 backend tests passed, including original STANDARD/MCG regressions, tenant-scoped
Arkoz identity/department mapping, decimal hours, paid full-day permission,
rest/sick/holiday codes, layout for 28/29/30/31 days, filter forwarding and filename.
Backend Maven package passed in a network-disabled container using mocks.
Frontend lint, production build and 57 regression tests passed.
Compose config passed using transient placeholder environment values.
The generated synthetic Excel was rendered and compared visually with the draft.
There is no migration or ISAPI source change; no physical-device write/test or
customer deployment was performed. Final backend and frontend Docker images built successfully;
the first frontend build had a transient registry DNS failure and its retry passed.
The Arkoz stack has not been started; authenticated browser and native Excel
application acceptance were not performed. ISAPI tests were not rerun because its
source is unchanged.
