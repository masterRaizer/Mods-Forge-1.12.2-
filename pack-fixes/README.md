# Pack fixes

`config/TinkersArsenal.cfg` — copy over `config/TinkersArsenal.cfg` in the instance folder.

Fixes the startup crash `Could not register Material "gold": It was already registered by Tinkers' Arsenal`:
Tinkers' Arsenal and Materialis both add the materials `gold` and `diamond`. This file turns them off in
Arsenal (`B:gold=false`, `B:diamond=false`), so Materialis provides them. Everything else is Arsenal 0.7.0 defaults.
