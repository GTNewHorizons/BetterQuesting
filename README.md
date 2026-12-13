BetterQuesting
============

A new and improved questing mod for Minecraft pack creators

When joining a server with quest caching support, the client stores quest and chapter definitions in
`.minecraft/betterquesting/cache`. It keeps the four most recently used snapshots and downloads definitions again
when the matching snapshot is missing. Player progress is sent on every login. You can disable caching with the
`Cache server quest database` client option.

Add-ons that edit an existing quest or chapter in place should call `SaveLoadHandler.INSTANCE.markDirty()` after
the edit so BetterQuesting saves the changes and refreshes the definitions sent on login.

### Restoring player progress in worlds with global quests

Stop the server before editing or restoring files in the world's `betterquesting/QuestProgress/` folder. Delete `betterquesting/GlobalQuestProgress.dat` if present, then start the server. BetterQuesting rebuilds this index from the player files, including when a restored file has the same size and modification time as the file it replaced.

If BetterQuesting cannot prepare global quest progress, it logs the read error and pauses global quests and their direct dependents. Once the file is readable again, run `/bq_admin retryglobalprogress` to resume without restarting the world. The command scans the player files on the server thread and may take a few seconds on a large world.

Standard Expansion
============

Contains all the basic tasks, rewards, importers and themes for the Better Questing mod

Quest Book
============

Contains a basic quest book item to give the player something to interact with if there are keybinding conflicts.

# CB-for-BQ
Command Blocks for Better Questing

 - Adds 3 Blocks:
 - Default Load Block to Load Quests after an update.
 - Hardcore Switch Block to activate/deactivate Hardcore Mode.
 - Reset Block to Reset Quests of the Player thats activating it.
 - Blocks can be used in MP but cannot be crafted.
 - works with BQ1 and SHOULD work with BQ2 aswell (untested)
