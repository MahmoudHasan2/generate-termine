# Generate Termine

A multi-tenant appointment platform for barber shops. The operator enters a shop's data once and the system generates that shop's own:

- online booking page
- admin dashboard for appointments
- digital loyalty card

*Deutsch: Terminplattform für Friseure. Salon anlegen, und Buchungsseite, Salon-Dashboard und Treuekarte werden automatisch erzeugt.*

![Platform admin](docs/platform-admin.png)

![Booking page](docs/booking.png)

## Stack
- PHP 8, isolated file storage per shop, session-based logins
- HTML, CSS, JavaScript front end
- Android app: Kotlin, Jetpack Compose
- iOS app: Swift, SwiftUI
- Optional SMS notifications and Firebase push

## What is in this repository
This is a showcase: the source of the **mobile apps** (`mobile/`, neutral branding) and an overview of the project.
The platform back end is private.

The apps talk to a server API that is not part of this repository; set your own API base URL to build them.
Fonts: Montserrat and Playfair Display (SIL Open Font License).
