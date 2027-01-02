# User flows and navigation

## Navigation map

```mermaid
flowchart LR
    start([App start]) --> session{Signed in?}
    session -- no --> signin[Sign in]
    signin -- "Skip" --> map
    privacy -- "Sign in or create an account" --> signin
    signin <--> register[Create account]
    signin -- success --> map
    register -- success --> map
    session -- yes --> map

    subgraph tabs[Bottom tabs]
        map[Map]
        stats[Stats]
        walk[Walk]
    end

    map -- "profile icon" --> privacy[Data and privacy]
    map -- "tap a place on the map or in the list" --> place[Place preview]
    place -- "Back" --> map
    place -- "Build a route here" --> preview
    walk -- "Build route" --> preview[Route preview]
    preview -- "Change" --> walk
    stats -- "Open the map" --> map
    stats -- "Map button on the globe" --> map
    preview -- "Start walk" --> map
    privacy -- "Sign out" --> signin
    privacy -- "Delete account" --> signin
```

## S1. Recording stopped

1. Recording is on but the phone has not delivered a location for 10 minutes. An alarm checks this in the background, and Android may run it up to 10 minutes late
2. A notification says "Recording stopped at 14:20" with the reason: no permission, location off, battery saver or unknown. Its button opens the matching settings
3. The map shows an amber banner above it that pushes the map down: "Recording stopped 12 min ago", with the same reason and action
4. "Later" hides the banner and the notification until 9:00 the next morning
5. When locations arrive again, a silent notification names the whole gap: "No recording from 14:20 to 15:05". It also covers the time when the phone was off

## S2. Place recommendation

0. Right after signing in or continuing without an account the app asks once what the user likes to find, from four groups: food, parks, culture and shops. "Skip for now" leaves it empty. The answer can be changed later under Data and privacy, Your interests
1. The map shows a list of places at the bottom. Dragging it up, tapping its title or tapping "Find something new" opens it over the map, and Back closes it. The search and filter buttons are in the header of the open list and change both the list and the dots on the map
2. The default list, For you, mixes three kinds of places within 1.5 km of the user: unvisited places within 500 m of the streets walked in the chosen period come first, then places close to the user, and up to three well known sights are spread among them. Without history only the last two are used. Outside the preloaded Vilnius catalogue the app first asks the server to load the areas around the user from OpenStreetMap, and the list grows as they finish
3. Each place gets a plain label instead of a score: "Overlooked" for a place the user has walked past many times, "On your way" for one right on a usual street, "Around the corner" for a short turn off it, "Just beyond" for one a little past where the user usually turns, and "Near you" for one close to where the user is. Places that fit the user's interests come first
4. The filter button offers For you, Popular or, with history, Near your usual routes, then place types and Closest first. When nothing is left near the usual routes, Look within 1 km repeats the search with a 1 km radius. A blue dot marks where the user is
5. "Not now" hides the place for 90 days with a five second Undo
6. Tapping a place opens its preview: the name in the search field at the top, the place on the map with the user's walks, its photo and the reason it was suggested. Back returns to the list. "Build a route here" plans a walking route from the current position to the place
7. If the user agreed to help the study, each tap sends anonymous feedback with the place's novelty levels, and a later stop at an opened place sends a visit. Feedback that cannot be sent waits in an outbox and is retried with the same id. The details are in [Study analytics](study-analytics.md)

## S3. Walk of a set length

1. On the Walk tab the user sets the length with a slider from 1 to 10 km in steps of 0.5 km. The walking time is shown next to the distance
2. The user chooses a loop or a different end point and whether to prefer new streets or places
3. Route preview tries eight directions, picks the one that crosses the most unvisited cells, and asks the routing service for a walking route through it
4. The preview shows length, time, kilometres of new streets, new places and the share of the route that is still unwalked. New places within 120 m of the route are points on the map, and tapping one shows its name and type. The panel slides up to list all of them in route order. "Start walk" puts the route on the map
5. If no route comes within 10% of the chosen length, the preview says "Closest route is 3.3 km" with the real length. "Use 3.3 km" accepts it, "Change" goes back to the length
6. If planning takes longer than 5 seconds, the preview says "This takes longer than usual" with "Try a shorter walk", which goes back to the length
7. During the walk, two accurate fixes in a row more than 50 m from the line rebuild the route from the current position without a dialog. A snackbar says "Route updated", and "Walk freely" removes the route and keeps the walk

## S4. Stats

1. The Stats tab uses the same periods as the map
2. It shows the cities and countries the walks were in, with flags and a globe, the distance walked with the next milestone, the walking pace with a playful label such as "Brisk walker", the time of day and the days of the week the user walks most, the favourite spots and the kinds of places nearby, and records such as the longest walk
3. The home city is drawn as a fog map where walked cells are clear, with the share explored within about 10 km of home. Street badges and the longest adventure with its route follow
4. Zooming the globe into a visited country shows a map button in the corner. It opens the map at the most visited city of that country
5. A period without walks shows a short message and a button back to the map

On the map itself, zooming far out shows the visited cities as glowing dots.

## Sign in and registration

1. Fields are validated on submit, then live while the user corrects them
2. Registration needs a valid email, a password of 10 to 128 characters and the same password again
3. Server answers are mapped back to the form: a taken email under the email field, wrong credentials under the form
