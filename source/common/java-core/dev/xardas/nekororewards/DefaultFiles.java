package dev.xardas.nekororewards;

/** The config files written on the first start. Only vanilla items, so they work in any modpack. */
final class DefaultFiles {
    private DefaultFiles() { }

    private static final String REWARD_HELP = """
            // A reward:
            //   "items": items as in /give, with a count after a space: ["minecraft:bread 8",
            //            "minecraft:fishing_rod[enchantments={levels:{'minecraft:lure':2}}]"]
            //   "pool": the name of a random pool (config/Nekoro/Rewards/pools/<name>.json), "rolls": how many items from it
            //   "pools": several pools, [{ "pool": "basic", "rolls": 2 }, { "pool": "rare", "rolls": 1 }]
            //   "xp": experience points
            //   "commands": commands run by the server, {player} = the player's name
            //   "name" and "icon" (an item): how the reward looks on the screen
            //   "choose": [reward, reward, ...] instead of all that: the player picks one of these rewards
            // Items of mods that are not installed are left out.
            """;

    static final String SETTINGS = """
            // Nekoro Rewards: settings. Every kind of reward has its own file in this folder; random pools are in pools/.
            // /reload applies changes. Rewards that were earned but not claimed wait until the player claims them.
            {
              // the hour (0-23, server time) when a new reward day starts
              "day_start_hour": 0,
              // minutes a player must be online on a day before it counts for daily, weekly, monthly and special day
              // rewards (0: at once)
              "minutes_online_per_day": 30,
              // when a player joins with rewards waiting: "screen" opens the rewards screen, "chat" only sends a
              // chat line, "none" does nothing
              "on_join": "chat",
              // a chat line when a new reward can be claimed during play
              "notify": true
            }
            """;

    static final String DAILY = """
            // Nekoro Rewards: a reward for every day the player is online (see minutes_online_per_day in settings.json),
            // and rewards for time online on the same day. Leave "reward" out to give only the "online" ones.
            """ + REWARD_HELP + """
            {
              "enabled": true,
              "reward": { "pool": "basic", "rolls": 1 },
              // rewards for minutes online today, counted again every day:
              //   "minutes": after how many minutes, "every": repeat it every so many minutes (0: once), "until": the
              //   last minute it repeats at, e.g. { "minutes": 20, "every": 20, "until": 600, "reward": { "pool": "basic" } }
              //   gives a reward after 20, 40, 60 ... 600 minutes online
              "online": []
            }
            """;

    static final String WEEKLY = """
            // Nekoro Rewards: a week of rewards, one for each day the player is online, counted from their first day.
            // After the last one it starts again. The list can have any length.
            """ + REWARD_HELP + """
            {
              "enabled": true,
              // true: a day without logging in starts the week again from the first reward
              // false: missed days are skipped, the week ends after 7 days online
              "reset_on_missed_day": false,
              "days": [
                { "items": ["minecraft:bread 8"] },
                { "items": ["minecraft:iron_ingot 4"] },
                { "pool": "basic", "rolls": 2 },
                { "items": ["minecraft:gold_ingot 4"] },
                { "items": ["minecraft:experience_bottle 8"] },
                { "pool": "basic", "rolls": 3 },
                { "name": "End of the week", "items": ["minecraft:diamond 2"], "pool": "basic", "rolls": 2 }
              ]
            }
            """;

    static final String MONTHLY = """
            // Nekoro Rewards: monthly rewards, in one of two ways:
            //   "mode": "calendar": rewards for given days of the month ("calendar"; "default" for every other day,
            //           leave it out for nothing). The player must be online on that day.
            //   "mode": "count": like the week, a list of rewards ("days"), one per day online, starting again after
            //           the last ("reset_on_missed_day" as in weekly.json)
            """ + REWARD_HELP + """
            {
              "enabled": true,
              "mode": "calendar",
              "calendar": {
                "1": { "name": "New month", "items": ["minecraft:emerald 8"], "pool": "basic", "rolls": 2 },
                "15": { "items": ["minecraft:golden_apple 2"] }
              },
              "reset_on_missed_day": false,
              "days": []
            }
            """;

    static final String SPECIAL = """
            // Nekoro Rewards: special days of the year ("MM-DD"), for players online on that day.
            """ + REWARD_HELP + """
            {
              "enabled": true,
              "days": {
                "01-01": { "name": "New Year", "items": ["minecraft:firework_rocket 16"] },
                "02-14": { "name": "Valentine's Day", "items": ["minecraft:pink_tulip 4", "minecraft:cake"] },
                "10-31": { "name": "Halloween", "items": ["minecraft:jack_o_lantern 4", "minecraft:pumpkin_pie 8"] },
                "12-24": { "name": "Christmas Eve", "items": ["minecraft:cake", "minecraft:cookie 16"], "pool": "basic", "rolls": 3 }
              }
            }
            """;

    static final String PLAYTIME = """
            // Nekoro Rewards: rewards for hours played in this world or on this server (not login days).
            // "hours": 0 is given on the first join, for example a starter kit. Hours can have decimals (0.5).
            """ + REWARD_HELP + """
            {
              "enabled": true,
              "rewards": [
                { "hours": 0, "reward": { "name": "Starter kit", "choose": [
                  { "name": "Miner", "icon": "minecraft:stone_pickaxe",
                    "items": ["minecraft:stone_pickaxe", "minecraft:torch 32", "minecraft:bread 16"] },
                  { "name": "Farmer", "icon": "minecraft:iron_hoe",
                    "items": ["minecraft:iron_hoe[enchantments={levels:{'minecraft:efficiency':2}}]", "minecraft:wheat_seeds 16",
                              "minecraft:bone_meal 16", "minecraft:bread 16"] },
                  { "name": "Fisher", "icon": "minecraft:fishing_rod",
                    "items": ["minecraft:fishing_rod[enchantments={levels:{'minecraft:lure':2,'minecraft:luck_of_the_sea':1}}]",
                              "minecraft:bread 16"] },
                  { "name": "Fighter", "icon": "minecraft:iron_sword",
                    "items": ["minecraft:iron_sword[enchantments={levels:{'minecraft:sharpness':1}}]", "minecraft:shield",
                              "minecraft:bread 16"] }
                ] } },
                { "hours": 1, "reward": { "pool": "basic", "rolls": 2 } },
                { "hours": 5, "reward": { "items": ["minecraft:diamond 2"] } },
                { "hours": 24, "reward": { "name": "A day of play", "items": ["minecraft:diamond 5"], "pool": "basic", "rolls": 3 } }
              ]
            }
            """;

    static final String LEVELS = """
            // Nekoro Rewards: rewards for skill levels of Nekoro RPG (nothing happens without that mod).
            //   "total": levels of all skills added up
            //   "total_every": a reward every so many total levels (0: off)
            //   "skills": per skill id (mining, woodcutting, farming, fishing, melee, archery, defense, agility, taming,
            //             husbandry, cooking, smithing, enchanting), or "any" for each skill on its own
            """ + REWARD_HELP + """
            {
              "enabled": true,
              "total": [
                { "level": 10, "reward": { "name": "Next skill kit", "choose": [
                  { "name": "Miner", "icon": "minecraft:iron_pickaxe", "items": ["minecraft:iron_pickaxe", "minecraft:torch 32"] },
                  { "name": "Farmer", "icon": "minecraft:iron_hoe", "items": ["minecraft:iron_hoe[enchantments={levels:{'minecraft:efficiency':3}}]", "minecraft:bone_meal 32"] },
                  { "name": "Fisher", "icon": "minecraft:fishing_rod", "items": ["minecraft:fishing_rod[enchantments={levels:{'minecraft:lure':3,'minecraft:luck_of_the_sea':2}}]"] },
                  { "name": "Fighter", "icon": "minecraft:bow", "items": ["minecraft:bow[enchantments={levels:{'minecraft:power':2}}]", "minecraft:arrow 64"] }
                ] } }
              ],
              "total_every": { "every": 25, "reward": { "pool": "basic", "rolls": 3 } },
              "skills": {
                "any": [
                  { "level": 50, "reward": { "items": ["minecraft:diamond 3"] } },
                  { "level": 100, "reward": { "name": "Master", "items": ["minecraft:netherite_ingot"] } }
                ]
              }
            }
            """;
}
