# In-game Prototype

Build **several radically different variants** of how something looks or feels in the running game, switchable live from one command. The user rides through the variants in a world, picks one (or steals bits from each), then throws the rest away.

If the question is about rules or state rather than what a player sees or steers, this is the wrong branch. Use [LOGIC.md](LOGIC.md).

## When this is the right shape

- "What should the bike look like?" A model, a texture, an animation, a HUD element, a screen.
- "How should it handle?" Speed, acceleration, steering, braking, what the controls do.
- Any time the user would otherwise argue about numbers or mockups they have never ridden.

## Two sub-shapes

**Look** variants are client code: they live in `src/client` and switch from a client command (`ClientCommandRegistrationCallback`).

**Feel** variants change how the entity behaves, so they run on the logical server: they live in `src/main` and switch from a server command (`CommandRegistrationCallback`), which keeps every connected player on the same variant.

A prototype that needs both gets both commands. Check both callbacks' current names per `docs/agents/minecraft.md` before writing them.

## Process

### 1. State the question and pick N

Default to **3 variants**. More than 5 stops being radically different and starts being noise, so cap there.

Write the plan in one line at the top of the prototype's main file:

> "Three handling models for the bike, switched with `/prototype handling <a|b|c>`."

### 2. Generate radically different variants

Variants must be **structurally different**: a different silhouette, a different control scheme, a different idea of what makes the bike fast. Three sets of slightly different constants is tuning, not a prototype. If two drafts come out too similar, redo one with an explicit ban on the other's central idea.

Give each variant a key and a short name (`b`, "momentum-based").

### 3. Wire the switch

- One command, `/prototype <thing> <variant>`, registered only when `FabricLoader.getInstance().isDevelopmentEnvironment()` is true, so a stray merge cannot ship it.
- On every switch, print the variant's key and name and the full relevant state (the constants in force, the model in use) to chat.
- Keep all of it in a package named `prototype`, next to the code it is prototyping for.

### 4. Hand it over

Give the user the two things they type: `./gradlew runClient`, and the command with its variant keys. For a multiplayer question, add `./gradlew runServer` and say which address to join.

For a look question, also add a client game test that cycles the variants and calls `context.takeScreenshot` on each, and show the screenshots: the user can compare before launching anything.

The interesting feedback is usually **"the steering from B with the top speed of C"**, which is the actual design they want.

### 5. Capture the answer and clean up

Once a variant has won, capture the answer (which variant and why), then capture the prototype the way the [SKILL](SKILL.md) describes. Rewrite the winner properly in the real code, and move the `prototype` package and its command onto the throwaway branch, out of main.

## Anti-patterns

- **Variants that differ only in numbers or colours.** That is tuning. Real variants disagree about the idea.
- **Feel variants on the client.** The server owns movement; a client-side variant feels right alone and wrong with anyone watching.
- **Persisting prototype state.** A variant choice saved into the world outlives the prototype. Hold it in memory.
- **Promoting the prototype directly.** It was written without tests, sync or validation. Rewrite it when you fold it in.
