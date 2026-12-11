# A Bicycle is its Parts

Bikemod's aim is realistic Bicycle building: frames, wheels, tires and the rest are crafted separately and swapped at a Workstand, with more tiers and types to come. So there is one Bicycle, made of exactly seven Parts, and every number that shapes its ride (weight, grip per surface, top speed, braking, gear count) comes from those Parts; the Bicycle has none of its own. A road, mountain or cargo Bicycle is a combination of Parts, not another kind of vehicle.

The first release ships this model with a single starter set, because a Bicycle's saved data and its registered ids cannot change once players have worlds.

## Considered Options

- **One self-contained Bicycle item now, Parts later.** Smaller first release, but Bicycles saved before Parts existed would need migrating or would break.
- **One vehicle kind per Bicycle type (road, mountain, cargo).** Simpler to tune each one, but every mix of Parts would need its own kind, and swapping a Part could not change the ride.

## Consequences

- The movement model takes Part-derived inputs and holds no constants of its own.
- A new Part must be an addition only: a new item and its numbers, with no change to the Bicycle.
- Some Parts carry no ride numbers: the handlebar and saddle are for looks only (decided in The Part model, issue #18). The rider's pedal power and mass are the rider's, not the Bicycle's.
- Anything that is true of every Bicycle regardless of Parts (it cannot be ridden in water, it has one rider) stays with the Bicycle.
