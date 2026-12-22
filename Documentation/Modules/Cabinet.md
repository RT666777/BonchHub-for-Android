# Cabinet sections

Electives, the teacher survey, certificates and Wi-Fi/LMS access live in `feature/cabinet`. They load like attestations: the server is asked first, and the phone reads the page itself when the server cannot reach the university or when the user turned on requests from the phone. `LkAccess.perform` makes that choice, see [Network.md](Network.md).

| Section | Server method | Page under `/cabinet/project/cabinet/forms/` | Menu key |
|---|---|---|---|
| Electives | `get_electives`, optional `term` | `dv.php`, another term is a POST of `schet` and `group` | 1888 |
| Teacher survey | `get_teacher_survey` | `anketa_prep.php` | 2109 |
| Certificates | `get_certificates` | `doc_zakaz_el.php`, the form is `?typedoc=1` | 2042 |
| Wi-Fi and LMS | `get_service_access` | `wifi.php` | 691 |

## Layers

- `core/lkdirect/LkServicePages` parses the pages. It throws `UnexpectedPage` when the heading is not the expected one, or when the page mentions Wi-Fi and no network can be read. A redesign then shows an error and not an empty section.
- `RetrofitCabinetServicesRemoteDataSource` turns a parsed page into the same DTO the server sends. `MockCabinetServicesRemoteDataSource` answers in that shape too.
- Until the server has read a page for the first time it answers with an empty body and without a real `updated_at`. The source then tries the phone and otherwise reports a failure, so "not read yet" is never shown or saved as "nothing here".
- `CabinetServicesWire` maps the DTO to the models in `feature/cabinet/domain`. Screens and view models use only those models.

## Password

The server path needs no password on the phone. If a section fails and the phone has no working cabinet password, the page offers to enter one. It opens the same sheet as the settings, checks the password with the cabinet and loads the section again.

## Is the choice of electives open

The server sends `status`, `starts_at` and `ends_at`. For a page read by the phone, `ElectivesNotice` decides by the same rules, in this order, in Moscow time:

1. the end has passed: closed;
2. the start is ahead: upcoming;
3. a row has a priority field that is not disabled or read-only: open;
4. the notice says in the past tense that the choice ended: closed;
5. the end of the period is known and has not passed: open;
6. otherwise unknown.

Dates count only in a phrase about the period of choice. "Результаты выбора до 20.12" is not a period, and "Выбор будет закрыт 25.12.2026" is its end. `Electives.statusAt` checks the dates again when the screen is drawn, so a saved answer does not stay open after its end.

## Read only

The app never sends a choice, an answer or an order. Those buttons open the cabinet website. The page that accepts an order was not found, and a wrong request would create a real order in the student's name. The student's name and email in the certificate form are not read.

## What was seen and what is assumed

The parsers were written from real pages in December 2026. The choice of electives was closed and every survey was answered, so these two states are inferred:

- the choice is open when a row has an active input or select;
- a survey waits for an answer when its row has an input named `dis`, which the page's own script refers to.

## Notifications

The server sends `lk_electives` and `lk_teacher_survey` pushes. The phone does not visit the cabinet in the background. The switches have the same names in `me/notifications`, and the pushes open `menu/electives` and `menu/teacher-survey`.

## Library

The library entry in the menu opens the university website and has no screen or route. Search does not list it: the catalogue is shared with the server and holds only `bonchhub://` links.
