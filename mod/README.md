# Cobblemon 1.5.2: what is known so far

| Question | Answer | Checked how |
|---|---|---|
| Battles without GraalJS | Yes. `mod/showdown/bundle.js` makes one script of Cobblemon's `showdown.zip`: 106 MB to 5.5 MB, 0.9 MB packed | 200 battles in a Chrome worker, output identical to the untouched files in Node |
| Kotlin in TeaVM | Yes, Kotlin 1.8.20 | 12 language checks in a Chrome worker |
| `kotlin-reflect` in TeaVM | No. `mod/types/kreflect` stands in for the six places that use it | 5 checks in a Chrome worker |
| Gson with generic types | Only after `mod/types/KeepTypes.java` | 7 checks in a Chrome worker |

Not tried yet: Fabric, the mixins, anything with the game itself, Firefox.
Showdown's output arrives after the call returns, not during it as in GraalJS. The new ShowdownService must queue it for the server's tick.

