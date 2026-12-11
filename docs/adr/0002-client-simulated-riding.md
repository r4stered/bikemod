# The rider's client simulates a ridden Bicycle

A ridden Bicycle is moved by its rider's client, as vanilla boats and horses are, and the server only checks the result: it compares the Bicycle's speed, averaged over about a second, with the fastest its Parts allow, and snaps it back past that. This goes against the rule that gameplay state changes on the server, on purpose: riding must never rubber-band and must feel smoother than any vanilla vehicle, and only the rider's own client can answer a key press with no round trip at any ping. With no rider, the server simulates the Bicycle from the same Minecraft-free movement module.

## Considered Options

- **Server-simulated, no prediction (the minecart way).** Fully authoritative and one copy of velocity, but every key press reaches the rider only after a round trip and the tracker's smoothing; steering feel would follow ping and the server's tick rate.
- **Server-simulated with prediction on the rider's client.** Authority and instant feel together, but vanilla has no input numbering, replay or correction smoothing for vehicles, and its own move-vehicle packets fight it. By far the most code and the most ways to desync.

## Consequences

- The server holds no velocity while the Bicycle is ridden. Speed is handed over explicitly: to the server at dismount (the last accepted step), to the rider's client at mount (the last velocity the server sent).
- Knockback, explosion pushes and wind charges do not move a ridden Bicycle, as for every vanilla vehicle.
- The server check is deliberately loose (speed only, with a margin). Acceleration, turn rate and per-surface speed are trusted to the client, because a tight check snaps honest riders back.
- Any difference between the client's and the server's collision or step-up shows as a snap back, so both must run the same movement code.
