# Fake Players 3.1.0 play-test checklist

Use a new creative world for each loader. Test with the built mod, not an older JAR already in the run directory. Record Minecraft version, loader, commit, result and any relevant log lines. Run the world on the same loader again after closing Minecraft to check persistence. All publishing is a separate approval step.

| Issue | Setup and expected result |
| --- | --- |
| #59 | Give a working Guard a sword and armour. Drop spare gear close to its route while it is fighting a hostile. It attacks without chasing the drops, and doesn't replace its equipment. Also leave a collectable item next to an idle fake with the corresponding slot empty; it can collect again after combat. |
| #60 | Mark a region with a tall tree or blocked log and at least one accessible tree. Give a Lumberjack an axe, saplings and a reachable deposit chest. It walks to a reachable stand within swing range, bypasses an inaccessible log, can fell the other tree and resumes after a deposit. Clear the obstruction and confirm it retries the deferred log. |
| #64 | Mark one- and two-layer elevated quarries with stone or glass immediately outside the marked box. Repeat with reversed corners and an ordinary deeper quarry. Check that the miner mines the selected layers but does not mine the boundaries or place a cap outside by default. Force a deposit or restart mid-job and repeat. Try enabling extra access on a disposable world and check the marked mining floor remains fixed. |
| #61 | Damage an idle fake and a worker below full health. Neither heals for the first 10 seconds after damage or while actively targeting a live enemy. Once safe, it heals half a heart about every four seconds and stops at full. Save during the damage cooldown and verify a reload doesn't skip it. |
| #63 | With the option off (default), place a fresh zombie and a fake without provoking either. The zombie doesn't seek the fake. With the server option on and a fresh test world, the zombie actively targets a visible fake; a nearer player is still a normal target, walls prevent initial acquisition, and teams can keep them friendly. Peaceful and neutral mob behaviour remain unchanged. |
| #62 | Bond two guards and one working fake. Start the guards and create a nearby squad. Copy a marked patrol from one guard and confirm both patrol it. Switch to owner escort and then worker escort; confirm they defend the ward without pausing its job. Log out, change dimension, kill/unload the ward, then return to a valid target. Guards wait safely when a ward is unavailable. Verify assignments survive restart and disband restores standalone patrols. Try a second player selecting a fake they don't own. |

## Short footage sequence

Record one continuous take from a clean in-game world: show the two guards patrolling together, switch them to escort a working fake and let them respond to a zombie. Then show a shallow marked quarry before and after, with blocks directly underneath visibly intact. Record the tested loader/version and build commit in the release review; don't imply other loaders or versions were played if they weren't.
