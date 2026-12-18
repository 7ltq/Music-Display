# Music Display 1.0.6

- Karaoke now uses independent begin and end timestamps for each word.
- Sustained words fill slowly without changing the speed of neighboring words.
- Duration-based glow builds during a word, peaks at its end and fades afterward.
- Longer words gain a small lift and subtle scale. Words under 0.5 seconds have no added glow.
- Added Enhanced LRC parsing with closing timestamps and TTML span timing support.
- Added the public AMLL TTML API as a word-timing source when LRCLIB provides line timings only.
- Updated Mini HUD, expanded player, settings previews and both in-world lyrics modes.
- When word timings are unavailable, the active line remains highlighted without a simulated word sweep.
- Instrumental gaps use the actual word end time when supplied by the source.

Word timing availability and accuracy depend on the lyrics source. Track title and artist are sent to the lyrics services. Supported platforms remain Windows x64 with Fabric API and the matching WalksyLib version.
