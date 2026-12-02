# Guide Tech

Separate mod: Russian in-game guide books to the tech mods of the pack (energy overview, IndustrialCraft 2 / HiTech,
Mekanism, Thermal, Immersive Engineering, Applied Energistics 2, Ender IO, Draconic Evolution, BuildCraft, Forestry,
Flux Networks). Same engine as guidetinker (Mantle book), one item `guidetech:guide` with one meta per book.

- **Books:** a book only shows in the creative tab when its mod is loaded. Right click to read. The guidetinker lectern
  (1.1.0+) accepts them: IMC `lecternBook` + `ItemGuide.getLecternBook(ItemStack)`.
- **Page types:** Mantle ones (text, crafting, smelting, structure with build animation, block_interaction, image) and
  `guidetech:machine` (a machine recipe: inputs, arrow, outputs, machine, text).
- **Dump:** in game `/gtdump` writes `guidetech-dump/` (items, blocks, fluids, mods, every JEI recipe category).
  Book scripts `tools/books/<key>.py` read it through `tools/gtlib.py`, which rejects any unknown id.
- **Screenshots:** `/gtshots <key|all> [from] [to] [frames]` pages through a book, saves `screenshots/guidetech/<key>/`
  and a `report.txt` with load errors. `/gtbook <key> [spread]` opens a book.
- **Build:** JDK 21 for Gradle (`JAVA_HOME=.../azul-21 ./gradlew build --no-daemon`); `libs/` (Mantle 1.3.3.55,
  JEI 4.15.0.287) is not committed.
