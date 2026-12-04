# Fake Players 3.1.0

## NEW

- fakes now slowly heal after combat. thanks to William for the suggestion! [#61](https://github.com/duzos/fakeplayer/issues/61)
- added guard squads. open Squads from a guard’s AI menu to create a squad, manage its members, share a patrol, defend you, or escort a working fake. thanks to baker for the suggestion! [#62](https://github.com/duzos/fakeplayer/issues/62)
- added `hostileMobsTargetFakes` in `config/players.json`. turn it on if you want hostile mobs to target fakes without being attacked first. it's off by default. thanks to baker for the suggestion! [#63](https://github.com/duzos/fakeplayer/issues/63)
- sneak-right-click the second corner with the Miner’s Region Marker to quarry down to the dimension floor. this keeps the marked footprint and skips bedrock and other unbreakable blocks. regular right-click still uses the two corners you marked. [#66](https://github.com/duzos/fakeplayer/issues/66)

## FIXED

- regular mob spawners now count nearby living fakes. loading the chunk by itself still isn't enough, and this doesn't change trial spawners or spawner minecarts. thanks to KinG for the report! [#67](https://github.com/duzos/fakeplayer/issues/67)

- fakes no longer stop fighting to chase dropped gear. they stop trying to grab items they can't pick up or that aren't there anymore. thanks to @Timi2013 for the report! [#59](https://github.com/duzos/fakeplayer/issues/59)
- lumberjacks skip logs they can't reach instead of getting stuck on one tree. they can replant from a reachable spot and carry on after unloading at the chest. thanks to Fizzik for the report! [#60](https://github.com/duzos/fakeplayer/issues/60)
- miners respect both marked heights. mark both corners at the same height to mine one layer. thanks to dreamy_raman837550 for the CurseForge report! [#64](https://github.com/duzos/fakeplayer/issues/64)
- with Quick Skin installed, possession uses the fake’s skin on its body and first-person arms, then restores your skin when you release it. thanks to user_64gxgruyg4ulrvsk for the CurseForge report! [#65](https://github.com/duzos/fakeplayer/issues/65)
- guard patrol points no longer cover Stock, and long job labels stay clear of their buttons. hover a shortened label for the full text.
