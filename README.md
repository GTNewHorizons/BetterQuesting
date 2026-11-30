BetterQuesting
============

A new and improved questing mod for Minecraft pack creators

### Restoring player progress in worlds with global quests

Stop the server before editing or restoring files in the world's `betterquesting/QuestProgress/` folder. Delete `betterquesting/GlobalQuestProgress.dat` if present, then start the server. BetterQuesting rebuilds this index from the player files, including when a restored file has the same size and modification time as the file it replaced.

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
