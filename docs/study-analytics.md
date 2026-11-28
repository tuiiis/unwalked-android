# Study analytics

The app can help the thesis study by reporting how people react to recommendations. It is off by default. A user turns it on under Data and privacy, Study, Help the study.

## What is sent

Each tap on a recommendation in Places for you sends one event to `POST /api/v1/feedback`. When the user later stops at a place they opened, the app sends one more event for it.

| Field | Example | Meaning |
|---|---|---|
| `eventId` | `3f0c…` | Random UUID made on the phone, so a retry is never counted twice |
| `recommendationType` | `nearby_new_place` | Which kind of recommendation it was |
| `action` | `accepted`, `dismissed` or `visited` | The user opened the place, chose Not now, or later went there |
| `category` | `cafe` | Category of the place, may be missing |
| `novelty` | `{"distance":"high","area":"medium","recency":"high","category":"low"}` | How new the place was for the user, by four measures |

The request carries no access token, so the server cannot link it to an account. It carries no coordinates, no place id, no route and no time of day.

## Novelty levels

The phone computes four measures from its own history and sends only a level for each. The numbers behind a level never leave the phone.

| Measure | What it looks at | Low | Medium | High |
|---|---|---|---|---|
| `distance` | Straight line from the place to the nearest street the user walks often | under 150 m | 150 to 350 m | 350 m or more |
| `area` | Share of the place's neighbourhood, an H3 cell of resolution 9 of about 0.1 km², that the user has walked | 30% or more | 10 to 30% | under 10% |
| `recency` | Time since the user was last in that neighbourhood or one next to it | under 30 days | 30 to 180 days | 180 days or more, or never |
| `category` | Earlier stops at places of the same category, among the places loaded for the search | 3 or more | 1 or 2 | none |

A stop counts towards a category when the place is the closest one within 60 m of where the user stayed.

## Visits

When the user opens a place, the phone remembers the place and its novelty levels. A visit is a stop of at least 5 minutes within 60 m of the place in the 30 days after opening it. The phone checks for visits when the app starts and when Places for you loads. After a visit or after 30 days without one the place is forgotten. The remembered places never leave the phone.

## When it is sent

| Situation | What happens |
|---|---|
| Consent is off | No event is created and no place is remembered |
| Consent is on and the phone is online | The event is sent right away |
| Consent is on and the phone is offline | The event waits in the local outbox and is retried with the same id when the app starts |
| Consent is turned off | Events still waiting in the outbox and remembered places are deleted |
| The user deletes all data | The outbox and remembered places are cleared together with the history |

## What the server keeps

The server stores the same fields and the day it received the event, without the time. After the retention window the raw events are folded into daily counts per type, action, category and novelty levels, and deleted. The study reads acceptance and visit rates per type and per novelty level from `GET /api/v1/feedback/stats`. The tables are described in the [data dictionary](https://github.com/tuiiis/unwalked-backend/blob/main/docs/database/data-dictionary.md).

## What others can see

The API does not log IP addresses. The Heroku router in front of it does record the client address of every request in its own logs, which Heroku keeps only briefly. The privacy notice has to mention this.
