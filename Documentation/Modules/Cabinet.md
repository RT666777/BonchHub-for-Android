# Cabinet sections

Electives, the teacher survey, certificates and Wi-Fi/LMS access live in `feature/cabinet`. The Bonch Hub server has no methods for them, so the phone reads the pages of `lk.sut.ru` itself, through `LkAccess.onPhone` and `LkDirectCabinet`. This needs the cabinet password saved on the device. Without it the screens ask for one.

| Section | Page under `/cabinet/project/cabinet/forms/` | Menu key |
|---|---|---|
| Electives | `dv.php`, another term is a POST of `schet` and `group` | 1888 |
| Teacher survey | `anketa_prep.php` | 2109 |
| Certificates | `doc_zakaz_el.php`, the form is `?typedoc=1` | 2042 |
| Wi-Fi and LMS | `wifi.php` | 691 |

`LkServicePages` parses them. It throws `UnexpectedPage` when the heading is not the expected one, so a redesign shows an error and not an empty section.

## Read only

The app never sends a choice, an answer or an order. Those buttons open the cabinet website. The page that accepts an order was not found, and a wrong request would create a real order in the student's name. The student's name and email in the certificate form are not read.

## What was seen and what is assumed

The parsers were written from real pages in December 2026. The choice of electives was closed and every survey was answered, so these two states are inferred:

- the choice is open when a row has an input or a select, or when the notice names a period of choice that has not ended;
- a survey waits for an answer when its row has an input named `dis`, which the page's own script refers to.

## Notifications

`CabinetWatcher` runs through WorkManager every six hours when there is a network. It notifies once when the choice opens and once for each new survey. It does not run in the demo. What was announced is kept in DataStore for each account. The switches are `lk_electives` and `lk_teacher_survey` in `me/notifications`.

## Moving it to the server

Add a `Retrofit…` source, wrap both in `LkAccess.perform` like `RetrofitAttestationRemoteDataSource`, and answer in the shape of the `Lk…` classes in `LkServicePages.kt`. When the server sends `lk_electives` and `lk_teacher_survey` pushes itself, remove `CabinetWatcher`, or students will be notified twice.
