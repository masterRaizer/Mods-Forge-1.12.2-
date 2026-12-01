# Pack fixes

`config/TinkersArsenal.cfg` — copy over `config/TinkersArsenal.cfg` in the instance folder.

Fixes the startup crash `Could not register Material "gold": It was already registered by Tinkers' Arsenal`:
Tinkers' Arsenal and Materialis both add the materials `gold` and `diamond`. This file turns them off in
Arsenal (`B:gold=false`, `B:diamond=false`), so Materialis provides them. Everything else is Arsenal 0.7.0 defaults.

`config/materialis.cfg` — copy over `config/materialis.cfg` in the instance folder.

Fixes the startup crash `Could not register Material "tin": It was already registered by Moar Tinkers`.
Materialis registers its materials without checking whether another mod already added them (Arsenal and
Tinkers' Backports do check). The blacklist turns off Materialis' `tin`, `aluminum`, `nickel`, `zinc` and `brass`,
which Moar Tinkers (loaded earlier) also adds; those materials still exist, provided by Moar Tinkers.
