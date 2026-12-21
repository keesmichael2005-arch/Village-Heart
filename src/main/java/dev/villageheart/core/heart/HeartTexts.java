package dev.villageheart.core.heart;

import java.util.LinkedHashMap;
import java.util.Map;

/** The client texts of the Heart screen (key to English). en_us.json must hold the same text (LangCoverageTest). */
public final class HeartTexts {
	private HeartTexts() {}

	public static final String PREFIX = "gui.villageheart.heart.";

	public static final Map<String, String> EN = new LinkedHashMap<>();

	static {
		// #148: the Heart as a book: the bookmarks, the page headings, and the People spread
		EN.put(PREFIX + "book.village", "Village");
		EN.put(PREFIX + "book.people", "People");
		EN.put(PREFIX + "book.buildings", "Buildings");
		EN.put(PREFIX + "book.stores", "Stores");
		EN.put(PREFIX + "book.market", "Market");
		EN.put(PREFIX + "book.members", "Members");
		EN.put(PREFIX + "book.guide", "Guide");
		EN.put(PREFIX + "book.needs_you", "Needs you");
		EN.put(PREFIX + "book.today", "Today");
		EN.put(PREFIX + "people.workers", "Workers");
		EN.put(PREFIX + "people.no_job", "No job");
		EN.put(PREFIX + "people.children", "Children");
		EN.put(PREFIX + "people.pick", "Pick someone on the left to open their page.");
		EN.put(PREFIX + "people.right_now", "Right now");
		EN.put(PREFIX + "people.level_short", "L%s");
		EN.put(PREFIX + "people.need.fed", "Fed");
		EN.put(PREFIX + "people.need.hungry", "Hungry");
		EN.put(PREFIX + "people.need.bed", "Bed");
		EN.put(PREFIX + "people.need.no_bed", "No bed");
		EN.put(PREFIX + "people.need.paid", "Paid");
		EN.put(PREFIX + "people.need.unpaid", "Unpaid");
		EN.put(PREFIX + "buildings.pick", "Click a building to see what it needs.");
		EN.put(PREFIX + "members.pick", "Click a player to change their rank.");
		EN.put(PREFIX + "book.towns", "Towns");
		// #132: villager lives (the Population tab, traits, life stories, teams and Move)
		EN.put(PREFIX + "tab.population", "Population");
		EN.put(PREFIX + "people.living", "Living");
		EN.put(PREFIX + "people.remembered", "Remembered");
		EN.put(PREFIX + "people.more", "... and %s more");
		EN.put(PREFIX + "people.none", "Nobody here yet");
		EN.put(PREFIX + "people.none_dead", "Nobody has died yet");
		EN.put(PREFIX + "people.unemployed", "Unemployed");
		EN.put(PREFIX + "people.baby", "Baby");
		EN.put(PREFIX + "people.nitwit", "Nitwit");
		EN.put(PREFIX + "people.job_level", "%s, level %s");
		EN.put(PREFIX + "people.died_day", "Died on day %s");
		EN.put(PREFIX + "people.back", "Back");
		EN.put(PREFIX + "people.loading", "Loading...");
		EN.put(PREFIX + "people.days", "%s days in the village");
		EN.put(PREFIX + "people.days.one", "%s day in the village");
		EN.put(PREFIX + "people.traits", "Traits");
		EN.put(PREFIX + "people.family", "Family");
		EN.put(PREFIX + "people.parent", "Parent: %s");
		EN.put(PREFIX + "people.child", "Child: %s");
		EN.put(PREFIX + "people.dead_mark", "%s (died)");
		EN.put(PREFIX + "people.origin.before", "Lived here before the Heart");
		EN.put(PREFIX + "people.origin.founding", "Was here when the Heart was placed");
		EN.put(PREFIX + "people.origin.born", "Born here");
		EN.put(PREFIX + "people.origin.arrived", "Came from elsewhere");
		EN.put(PREFIX + "people.best_friend", "Best friend: %s (%s)");
		EN.put(PREFIX + "people.friend", "Friend: %s (%s)");
		EN.put(PREFIX + "people.dislike", "Dislikes: %s (%s)");
		EN.put(PREFIX + "people.no_friends", "No friends yet");
		EN.put(PREFIX + "people.no_dislikes", "Dislikes nobody");
		EN.put(PREFIX + "people.friends", "Friends");
		EN.put(PREFIX + "people.dislikes", "Dislikes");
		EN.put(PREFIX + "people.story", "Life story");
		EN.put(PREFIX + "people.day", "Day %s");
		EN.put(PREFIX + "people.trait_tip", "Hover a trait to see what it does");
		EN.put(PREFIX + "team", "Team %s%%");
		EN.put(PREFIX + "team.tip", "How this worker gets on in its building:");
		EN.put(PREFIX + "team.likes", "Likes %s (%s)");
		EN.put(PREFIX + "team.dislikes", "Dislikes %s (%s)");
		EN.put(PREFIX + "team.none", "No friends or dislikes here: no team effect");
		EN.put(PREFIX + "place.button", "%s at %s, %s");
		EN.put(PREFIX + "place.button_short", "%s %s, %s");
		EN.put(PREFIX + "place.free", "%s free");
		EN.put(PREFIX + "place.none", "No building of this job has a free slot");
		EN.put(PREFIX + "place.tip", "Pick the building: the team effect shows how this villager would get on with the workers there.");
		EN.put(PREFIX + "move", "Move");
		EN.put(PREFIX + "move.tip", "Move to another building of the same job: keeps job, level, XP and pay");
		EN.put(PREFIX + "move.confirm", "Move here");
		EN.put(PREFIX + "move.none", "No other building of this job has a free slot");
		EN.put(PREFIX + "trait.hard_worker", "Hard Worker");
		EN.put(PREFIX + "trait.hard_worker.info", "Works 10% faster.");
		EN.put(PREFIX + "trait.lazy", "Lazy");
		EN.put(PREFIX + "trait.lazy.info", "Works 10% slower.");
		EN.put(PREFIX + "trait.quick_learner", "Quick Learner");
		EN.put(PREFIX + "trait.quick_learner.info", "Gains job XP 25% faster.");
		EN.put(PREFIX + "trait.early_riser", "Early Riser");
		EN.put(PREFIX + "trait.early_riser.info", "Starts work 500 ticks (25 seconds) earlier, and leaves the Tavern at 12000 instead of 13000.");
		EN.put(PREFIX + "trait.night_owl", "Night Owl");
		EN.put(PREFIX + "trait.night_owl.info", "Starts work 500 ticks (25 seconds) later. As a guard on the night shift it does 10% more damage.");
		EN.put(PREFIX + "trait.glutton", "Glutton");
		EN.put(PREFIX + "trait.glutton.info", "Eats 20% more food. The Overview's food days count it.");
		EN.put(PREFIX + "trait.light_eater", "Light Eater");
		EN.put(PREFIX + "trait.light_eater.info", "Eats 20% less food.");
		EN.put(PREFIX + "trait.sturdy", "Sturdy");
		EN.put(PREFIX + "trait.sturdy.info", "Has 4 more health (2 hearts).");
		EN.put(PREFIX + "trait.brave", "Brave");
		EN.put(PREFIX + "trait.brave.info", "As a guard it does 10% more damage, and falls back only below 30% health (others at 50%).");
		EN.put(PREFIX + "trait.timid", "Timid");
		EN.put(PREFIX + "trait.timid.info", "As a guard it falls back below 70% health. Walks to shelter 15% faster.");
		EN.put(PREFIX + "trait.chatty", "Chatty");
		EN.put(PREFIX + "trait.chatty.info", "Greets twice as often. Friendships (and grudges) build 1.5 times as fast.");
		EN.put(PREFIX + "trait.shy", "Shy");
		EN.put(PREFIX + "trait.shy.info", "Greets half as often. Friendships (and grudges) build half as fast.");
		EN.put(PREFIX + "trait.social", "Social");
		EN.put(PREFIX + "trait.social.info", "Goes to the Tavern every night.");
		EN.put(PREFIX + "trait.homebody", "Homebody");
		EN.put(PREFIX + "trait.homebody.info", "Goes to the Tavern only 1 night in 4.");
		EN.put(PREFIX + "story.founding", "Was here when the Heart was placed");
		EN.put(PREFIX + "story.born", "Born to %s and %s");
		EN.put(PREFIX + "story.born_one", "Born to %s");
		EN.put(PREFIX + "story.arrived", "Arrived in the village");
		EN.put(PREFIX + "story.grew_up", "Grew up");
		EN.put(PREFIX + "story.hired", "Hired as %s");
		EN.put(PREFIX + "story.fired", "Left the job of %s");
		EN.put(PREFIX + "story.moved", "Moved to another %s");
		EN.put(PREFIX + "story.level_up", "Reached level %2$s as %1$s");
		EN.put(PREFIX + "story.new_friend", "Became friends with %s");
		EN.put(PREFIX + "story.best_friend", "%s became the best friend");
		EN.put(PREFIX + "story.new_dislike", "Fell out with %s");
		EN.put(PREFIX + "story.child_born", "A child was born: %s");
		EN.put(PREFIX + "story.friend_died", "Lost a friend: %s");
		EN.put(PREFIX + "story.family_died", "Lost family: %s");
		EN.put(PREFIX + "story.survived_raid", "Survived a raid");
		EN.put(PREFIX + "story.survived_siege", "Survived a siege");
		EN.put(PREFIX + "story.raid_kills", "Felled %s raiders in a raid");
		EN.put(PREFIX + "story.raid_kills.one", "Felled %s raider in a raid");
		EN.put(PREFIX + "story.caravan_trip", "Went with the caravan");
		EN.put(PREFIX + "story.strike", "Went on strike");
		EN.put(PREFIX + "story.tavern_play", "Played at the Tavern for the first time");
		EN.put(PREFIX + "story.died", "Died: %s");
		EN.put(PREFIX + "tab.overview", "Overview");
		EN.put(PREFIX + "tab.villagers", "Villagers");
		EN.put(PREFIX + "tab.buildings", "Buildings");
		EN.put(PREFIX + "tab.stockpile", "Stockpile");
		EN.put(PREFIX + "tab.ranks", "Ranks");
		EN.put(PREFIX + "tab.trade", "Trade");
		EN.put(PREFIX + "trade.none", "No merchant: hire one at a Market to send caravans");
		EN.put(PREFIX + "trade.idle", "The caravan waits for its first prep day (the next start of work)");
		EN.put(PREFIX + "trade.prep", "Prep day: caravan %s leaves at the next start of work. Check its chest.");
		EN.put(PREFIX + "trade.away", "The caravan is away: back in %s days");
		EN.put(PREFIX + "trade.away.one", "The caravan is away: back in %s day");
		EN.put(PREFIX + "trade.guard_on", "A guard goes with the caravan: it is never robbed");
		EN.put(PREFIX + "trade.guard_off", "No guard goes: 1 trip in 4 is robbed");
		EN.put(PREFIX + "trade.no_guard", "Unguarded: no guard is hired, 1 trip in 4 is robbed");
		EN.put(PREFIX + "trade.orders", "Orders: %s of %s chest slots, cost %s (fee on sales %s)");
		EN.put(PREFIX + "trade.last_tip", "Last trip %s: sold %s for %s; %s came home.");
		EN.put(PREFIX + "trade.last_robbed", "Last trip %s was robbed: the goods and orders were lost");
		EN.put(PREFIX + "trade.last_dropped_tip", "%s left off: the treasury could not pay or the chests could not carry them.");
		EN.put(PREFIX + "trade.last_none", "No trip yet");
		EN.put(PREFIX + "trade.rumour_glut", "A caravan from %s flooded the market with %s.");
		EN.put(PREFIX + "trade.rumour_short", "%s is short of %s: the price is up.");
		EN.put(PREFIX + "trade.rumour_none", "No news from the other towns this cycle");
		// #155: shorter wordings of button labels too long for a page (nothing in the book is cut off with "…"; the long one is the tooltip)
		EN.put(PREFIX + "villagers.job_short", "%s (%s free)");
		EN.put(PREFIX + "place.none_short", "No free slot");
		EN.put(PREFIX + "move.none_short", "No other free slot");
		EN.put(PREFIX + "confirm_trades_short", "Confirm (trades lost)");
		EN.put(PREFIX + "ranks.transfer_confirm_short", "Confirm transfer");
		// #155: the caravan's short lines on the Market, each designed to fit the page whole (the sentences above are their tooltips)
		EN.put(PREFIX + "trade.line.none", "No merchant hired");
		EN.put(PREFIX + "trade.line.idle", "Waiting for prep day");
		EN.put(PREFIX + "trade.line.prep", "Prep: leaves tomorrow");
		EN.put(PREFIX + "trade.line.away", "Away: home in %s days");
		EN.put(PREFIX + "trade.line.away.one", "Away: home in %s day");
		EN.put(PREFIX + "trade.line.away_today", "Away: home today");
		EN.put(PREFIX + "trade.line.no_guard", "No guard: 1 in %s robbed");
		EN.put(PREFIX + "trade.line.guard_off", "Guard off: 1 in %s robbed");
		EN.put(PREFIX + "trade.line.guard_on", "Guard goes with it");
		EN.put(PREFIX + "trade.line.orders", "Orders: %s/%s slots, %s");
		EN.put(PREFIX + "trade.line.orders_short", "Orders: %s/%s, %s");
		EN.put(PREFIX + "trade.line.orders_shortest", "%s/%s slots, %s");
		EN.put(PREFIX + "trade.line.last_none", "No trip yet");
		EN.put(PREFIX + "trade.line.last_robbed", "Last trip: robbed");
		EN.put(PREFIX + "trade.line.last", "Last trip: %s, %s");
		EN.put(PREFIX + "trade.line.last_short", "Last trip: %s");
		EN.put(PREFIX + "trade.line.news", "News from %s towns");
		EN.put(PREFIX + "trade.line.news.one", "News from %s town");
		EN.put(PREFIX + "trade.line.no_news", "No news this cycle");
		EN.put(PREFIX + "trade.prices", "Your goods: price a stack, rule");
		EN.put(PREFIX + "trade.prices_contracts", "Your goods: price a stack");
		EN.put(PREFIX + "trade.offers", "Other towns' goods");
		EN.put(PREFIX + "trade.no_prices", "Nothing in Storage has a price yet");
		EN.put(PREFIX + "trade.no_offers", "The towns list their goods on the prep day");
		EN.put(PREFIX + "trade.more_prices", "%s more kinds");
		EN.put(PREFIX + "trade.rule.keep", "Keep %s");
		EN.put(PREFIX + "trade.rule.never", "Never");
		EN.put(PREFIX + "trade.rule.food", "%s days");
		EN.put(PREFIX + "trade.rule.food.one", "%s day");
		EN.put(PREFIX + "trade.tag.sale", "Sale");
		EN.put(PREFIX + "trade.tag.flooded", "Flooded");
		EN.put(PREFIX + "trade.tag.demand", "In demand");
		EN.put(PREFIX + "trade.price_tip", "%s: %s each, %se a stack of %s (%s), %s in Storage");
		EN.put(PREFIX + "trade.price_tip_single", "%s: %s each (%s), %s in Storage");
		EN.put(PREFIX + "trade.offer_tip", "Listed by %s: %s %s for %s");
		EN.put(PREFIX + "trade.btn.less", "-16");
		EN.put(PREFIX + "trade.btn.more", "+16");
		EN.put(PREFIX + "trade.btn.sell_all", "Sell all");
		EN.put(PREFIX + "trade.btn.never", "Never");
		EN.put(PREFIX + "trade.btn.reset", "Reset");
		EN.put(PREFIX + "trade.btn.guard_on", "Guard: on");
		EN.put(PREFIX + "trade.btn.guard_off", "Guard: off");
		EN.put(PREFIX + "trade.btn.order", "Order");
		EN.put(PREFIX + "trade.btn.cancel", "Cancel");
		EN.put(PREFIX + "trade.search", "Search goods");
		EN.put(PREFIX + "trade.search_short", "Search");
		EN.put(PREFIX + "trade.goods", "Your goods");
		EN.put(PREFIX + "trade.view.goods", "Towns' goods");
		EN.put(PREFIX + "trade.view.contracts", "Contracts (%s)");
		EN.put(PREFIX + "trade.contracts.asks", "Towns ask (2 at most):");
		EN.put(PREFIX + "trade.contracts.none", "Offers come on the prep day");
		EN.put(PREFIX + "trade.contracts.posted", "You ask (%s of %s):");
		EN.put(PREFIX + "trade.contracts.post_hint", "Pick goods at left, then Post");
		EN.put(PREFIX + "trade.contract.due", "due %s");
		EN.put(PREFIX + "trade.contract_tip", "%s asks for %s. Reward %s if all arrive by caravan %s (%s). Part: half the rate. Nothing: a quarter of the reward is charged.");
		EN.put(PREFIX + "trade.contract_tip_accepted", "Accepted: %s asks for %s. Reward %s if all arrive by caravan %s (%s). The goods go first, from the caravan chests, then Storage.");
		EN.put(PREFIX + "trade.difficulty.easy", "easy");
		EN.put(PREFIX + "trade.difficulty.medium", "medium");
		EN.put(PREFIX + "trade.difficulty.hard", "hard");
		EN.put(PREFIX + "trade.posted_row", "%s/%s for %se");
		EN.put(PREFIX + "trade.posted_tip", "You asked for %s %s at %s each (today %s): %s held, %s filled, due on caravan %s. The rest of the money comes back after it.");
		EN.put(PREFIX + "trade.posted_tip_cancel", "You asked for %s %s at %s each (today %s): %s held, %s filled, due on caravan %s. Cancel before the caravan leaves: all of it comes back.");
		EN.put(PREFIX + "trade.last_contracts_tip", "Contracts: %s in rewards, %s charged, %s goods came in for your posted contracts.");
		EN.put(PREFIX + "trade.btn.qty", "Qty %s");
		EN.put(PREFIX + "trade.btn.price", "%s%%");
		EN.put(PREFIX + "trade.btn.due", "Due %s");
		EN.put(PREFIX + "trade.btn.post", "Post");
		EN.put(PREFIX + "trade.btn.accept", "Accept");
		EN.put(PREFIX + "trade.qty_tip", "How many to ask the towns for");
		EN.put(PREFIX + "trade.pct_tip", "Your price per item, as a share of today's price: at or above it fills in full on the next caravan, below it fills slower");
		EN.put(PREFIX + "trade.due_tip", "The caravan it is due on (1 = the next one): after it, the money for what did not fill comes back");
		EN.put(PREFIX + "trade.post_tip", "Post: %s %s at %s each (%s of today's price). %s is held from the treasury. Due on caravan %s.");
		EN.put(PREFIX + "trade.post_pick", "Pick the goods in the list on the left first");
		EN.put(PREFIX + "tab.locked", "Residents and above can see this");
		EN.put(PREFIX + "tab.ranks_locked", "Only the Owner and Stewards can manage ranks");
		EN.put(PREFIX + "locked.body", "Residents and above can see this tab.");
		EN.put(PREFIX + "overview.title", "%s's village");
		EN.put(PREFIX + "overview.tier", "Tier: %s");
		EN.put(PREFIX + "overview.next_tier", "Next tier: %s");
		EN.put(PREFIX + "overview.top_tier", "Highest tier reached");
		EN.put(PREFIX + "overview.next_tier_ready", "Next tier: %s (at dawn)");
		EN.put(PREFIX + "goal.population", "Population %s / %s");
		EN.put(PREFIX + "goal.workers", "Workers %s / %s");
		EN.put(PREFIX + "goal.guards", "Guards %s / %s");
		EN.put(PREFIX + "goal.storage", "A valid Storage");
		EN.put(PREFIX + "goal.farmhouse", "A valid Farmhouse");
		EN.put(PREFIX + "goal.kitchen", "A valid Kitchen");
		EN.put(PREFIX + "goal.fed_days", "Fed days in a row %s / %s");
		EN.put(PREFIX + "goal.dawn_treasury", "Treasury at a dawn %s / %s");
		// #148: a counted goal's name on its own line in the book, its count right-aligned beside it
		EN.put(PREFIX + "goal.population.name", "Population");
		EN.put(PREFIX + "goal.workers.name", "Workers");
		EN.put(PREFIX + "goal.guards.name", "Guards");
		EN.put(PREFIX + "goal.fed_days.name", "Fed days in a row");
		EN.put(PREFIX + "goal.dawn_treasury.name", "Treasury at dawn");
		EN.put(PREFIX + "overview.population", "Population %s (beds %s)");
		EN.put(PREFIX + "overview.population_tip", "Unemployed villagers count only while nearby.");
		EN.put(PREFIX + "overview.workers", "Workers %s / %s slots");
		EN.put(PREFIX + "overview.food", "Food: %s days");
		EN.put(PREFIX + "overview.food_none", "Food: -");
		EN.put(PREFIX + "overview.treasury", "Treasury: %s");
		EN.put(PREFIX + "overview.wages", "Wages tomorrow: %s");
		EN.put(PREFIX + "overview.wages_none", "Wages tomorrow: -");
		EN.put(PREFIX + "deposit_all", "Deposit all");
		EN.put(PREFIX + "deposit_all.tip", "Deposit every emerald you carry");
		EN.put(PREFIX + "withdraw_one", "Withdraw 1");
		EN.put(PREFIX + "withdraw_stack", "Withdraw 64");
		EN.put(PREFIX + "withdraw.tip", "Only the Owner and Stewards can take emeralds out");
		// #146: Move the Heart
		EN.put(PREFIX + "move_heart", "Move the Heart");
		EN.put(PREFIX + "move_heart.tip", "Pack the Heart into an item. The village keeps running. Place it near a bell inside the village to move it there.");
		EN.put(PREFIX + "move_heart.not_allowed", "Only the Owner and Stewards can move the Heart");
		EN.put(PREFIX + "overview.no_alerts", "No alerts");
		EN.put(PREFIX + "overview.more_alerts", "(+%s more)");
		EN.put(PREFIX + "overview.recent_deaths", "Recent deaths");
		EN.put(PREFIX + "overview.death_row", "%s (%s): %s, day %s");
		EN.put(PREFIX + "overview.death_raid", "%s (raid)");
		EN.put(PREFIX + "overview.death_no_job", "Villager");
		EN.put(PREFIX + "villagers.none", "No villagers nearby.");
		EN.put(PREFIX + "villagers.more", "+%s more villagers");
		EN.put(PREFIX + "villagers.unemployed", "Unemployed");
		EN.put(PREFIX + "villagers.level", "%s L%s");
		EN.put(PREFIX + "villagers.level_capped", "Needs a %s to reach level %s");
		EN.put(PREFIX + "villagers.nitwit", "Nitwit");
		EN.put(PREFIX + "villagers.nitwit_note", "Nitwits cannot work.");
		EN.put(PREFIX + "villagers.job", "Job: %s (%s free)");
		EN.put(PREFIX + "villagers.job_none", "No jobs available");
		EN.put(PREFIX + "fire", "Fire");
		EN.put(PREFIX + "assign", "Assign");
		EN.put(PREFIX + "confirm_trades", "Confirm: loses its trades");
		EN.put(PREFIX + "check_now", "Check now");
		EN.put(PREFIX + "assign.tier_locked", "The village is too small for that job.");
		EN.put(PREFIX + "assign.no_slot", "No free job block for that job.");
		EN.put(PREFIX + "buildings.none", "No buildings yet.");
		EN.put(PREFIX + "buildings.more", "+%s more buildings");
		EN.put(PREFIX + "buildings.coords", "(%s, %s, %s)");
		EN.put(PREFIX + "status.valid", "Valid");
		EN.put(PREFIX + "status.invalid", "Invalid");
		EN.put(PREFIX + "status.unchecked", "Not checked");
		EN.put(PREFIX + "status.deferred", "Cannot check now");
		EN.put(PREFIX + "detail.slots", "Slots %s/%s");
		EN.put(PREFIX + "detail.no_slots", "No slots");
		EN.put(PREFIX + "detail.homes", "Homes %s");
		EN.put(PREFIX + "detail.containers", "Containers %s");
		EN.put(PREFIX + "detail.none", "");
		EN.put(PREFIX + "reasons.more", "(+%s more)");
		EN.put(PREFIX + "reasons.none", "No problems found.");
		EN.put(PREFIX + "stock.none", "Nothing stored.");
		EN.put(PREFIX + "stock.line1", "%s items in %s Storage, %s of %s slots free");
		EN.put(PREFIX + "stock.line2", "Food: %s nutrition (%s days)");
		EN.put(PREFIX + "stock.line2_none", "Food: %s nutrition");
		EN.put(PREFIX + "stock.more", "+%s more kinds");
		EN.put(PREFIX + "stock.count", "\u00d7 %s");
		EN.put(PREFIX + "stock.market_sold", "Last caravan brought %s");
		EN.put(PREFIX + "stock.market_none", "No merchant: nothing is sold");
		EN.put(PREFIX + "stock.for_sale", "Up to %s for sale above the reserve");
		EN.put(PREFIX + "reserve.label_food", "Keep: food");
		EN.put(PREFIX + "reserve.days", "%s days");
		EN.put(PREFIX + "reserve.days.one", "%s day");
		EN.put(PREFIX + "reserve.label_items", "other items");
		EN.put(PREFIX + "reserve.each", "%s each");
		EN.put(PREFIX + "reserve.food_less", "-");
		EN.put(PREFIX + "reserve.food_more", "+");
		EN.put(PREFIX + "reserve.items_less", "-16");
		EN.put(PREFIX + "reserve.items_more", "+16");
		EN.put(PREFIX + "activity.working", "Working");
		EN.put(PREFIX + "activity.idle", "Idle");
		EN.put(PREFIX + "activity.going_home", "Going home");
		EN.put(PREFIX + "activity.sleeping", "Sleeping");
		EN.put(PREFIX + "activity.resting", "Resting");
		EN.put(PREFIX + "activity.meeting", "Meeting");
		EN.put(PREFIX + "activity.panicking", "Panicking");
		EN.put(PREFIX + "activity.hiding", "Hiding");
		EN.put(PREFIX + "activity.away", "Away");
		EN.put(PREFIX + "activity.other", "Busy");
		EN.put(PREFIX + "activity.storage_full", "Storage full");
		EN.put(PREFIX + "activity.storage_unreachable", "Storage unreachable");
		EN.put(PREFIX + "activity.workplace_invalid", "No workstation");
		EN.put(PREFIX + "activity.needs_tool", "Needs tool");
		EN.put(PREFIX + "activity.needs_tool.axe", "Needs axe");
		EN.put(PREFIX + "activity.needs_tool.pickaxe", "Needs pickaxe");
		EN.put(PREFIX + "activity.needs_tool.hoe", "Needs hoe");
		EN.put(PREFIX + "activity.needs_tool.axe_or_sword", "Needs axe or sword");
		EN.put(PREFIX + "activity.too_hungry", "Too hungry to work");
		EN.put(PREFIX + "activity.on_strike", "On strike");
		// M18: guards
		EN.put(PREFIX + "activity.patrolling", "Patrolling");
		EN.put(PREFIX + "activity.fighting", "Fighting");
		EN.put(PREFIX + "activity.equipping", "Fetching gear");
		EN.put(PREFIX + "activity.training", "Training");
		EN.put(PREFIX + "activity.wounded", "Wounded, resting");
		EN.put(PREFIX + "shift.day_auto", "Day shift (auto)");
		EN.put(PREFIX + "shift.night_auto", "Night shift (auto)");
		EN.put(PREFIX + "shift.day_pinned", "Day shift");
		EN.put(PREFIX + "shift.night_pinned", "Night shift");
		EN.put(PREFIX + "shift.button", "Shift: %s");
		EN.put(PREFIX + "shift.choice.0", "Auto");
		EN.put(PREFIX + "shift.choice.1", "Day");
		EN.put(PREFIX + "shift.choice.2", "Night");
		EN.put(PREFIX + "role.button", "Role: %s");
		EN.put(PREFIX + "role.sword", "Sword");
		EN.put(PREFIX + "role.bow", "Bow");
		// M19a: a worker making its own tool, and why it cannot
		EN.put(PREFIX + "activity.making_wooden_tool", "Making a wooden tool");
		EN.put(PREFIX + "activity.making_wooden_tool.axe", "Making a wooden axe");
		EN.put(PREFIX + "activity.making_wooden_tool.pickaxe", "Making a wooden pickaxe");
		EN.put(PREFIX + "activity.making_wooden_tool.hoe", "Making a wooden hoe");
		EN.put(PREFIX + "activity.making_wooden_tool.axe_or_sword", "Making a wooden sword");
		EN.put(PREFIX + "activity.making_stone_tool", "Making a stone tool");
		EN.put(PREFIX + "activity.making_stone_tool.axe", "Making a stone axe");
		EN.put(PREFIX + "activity.making_stone_tool.pickaxe", "Making a stone pickaxe");
		EN.put(PREFIX + "activity.making_stone_tool.hoe", "Making a stone hoe");
		EN.put(PREFIX + "activity.making_stone_tool.axe_or_sword", "Making a stone sword");
		EN.put(PREFIX + "activity.tool_no_materials", "Needs a tool (no wood)");
		EN.put(PREFIX + "activity.tool_no_materials.axe", "Needs axe (no wood)");
		EN.put(PREFIX + "activity.tool_no_materials.pickaxe", "Needs pickaxe (no wood)");
		EN.put(PREFIX + "activity.tool_no_materials.hoe", "Needs hoe (no wood)");
		EN.put(PREFIX + "activity.tool_no_materials.axe_or_sword", "Needs sword (no wood)");
		EN.put(PREFIX + "activity.tool_no_space", "Needs a tool (no room)");
		EN.put(PREFIX + "activity.tool_no_space.axe", "Needs axe (no room)");
		EN.put(PREFIX + "activity.tool_no_space.pickaxe", "Needs pickaxe (no room)");
		EN.put(PREFIX + "activity.tool_no_space.hoe", "Needs hoe (no room)");
		EN.put(PREFIX + "activity.tool_no_space.axe_or_sword", "Needs sword (no room)");
		EN.put(PREFIX + "activity.no_work", "Nothing to do");
		EN.put(PREFIX + "activity.no_work.lumberjack", "No trees within 32 blocks");
		EN.put(PREFIX + "activity.needs_flag", "Needs a flag");
		EN.put(PREFIX + "activity.needs_flag.lumberjack", "Needs a chopping flag");
		EN.put(PREFIX + "activity.no_work.builder", "No blueprint to build");
		EN.put(PREFIX + "buildings.builds", "Builds");
		EN.put(PREFIX + "builds.builder", "Builder: %s");
		EN.put(PREFIX + "activity.needs_materials", "Needs materials");
		EN.put(PREFIX + "activity.blocked", "Build blocked");
		EN.put(PREFIX + "activity.no_work.farmer", "No farmland within 24 blocks");
		EN.put(PREFIX + "activity.no_work.miner", "No valid Mineshaft");
		EN.put(PREFIX + "activity.away_working", "Away (working)");
		EN.put(PREFIX + "activity.away_working.miner", "Away (mining)");
		EN.put(PREFIX + "activity.site_unreachable", "Can't reach its site");
		EN.put(PREFIX + "activity.site_unreachable.miner", "Can't reach the Mineshaft");
		EN.put(PREFIX + "activity.needs_fuel", "Needs fuel");
		EN.put(PREFIX + "activity.no_work.cook", "Nothing to cook");
		EN.put(PREFIX + "activity.no_work.rancher", "No valid Pen");
		EN.put(PREFIX + "activity.site_unreachable.rancher", "Can't reach a Pen");
		EN.put(PREFIX + "activity.needs_feed", "Needs feed");
		EN.put(PREFIX + "activity.no_work.merchant", "Nothing to sell (all stock is within the reserve)");
		EN.put(PREFIX + "activity.site_unreachable.merchant", "Can't reach its stall");
		EN.put(PREFIX + "activity.daily_limit", "Sold today's limit");
		EN.put(PREFIX + "activity.treasury_full", "Treasury full");
		EN.put(PREFIX + "activity.smithing", "Smithing");
		EN.put(PREFIX + "activity.building_golem", "Building an iron golem");
		EN.put(PREFIX + "activity.needs_material", "Needs material");
		EN.put(PREFIX + "activity.needs_villagers", "Too few villagers for a golem");
		EN.put(PREFIX + "activity.no_work.blacksmith", "Nothing to smith");
		EN.put(PREFIX + "activity.sheltering", "Sheltering");
		EN.put(PREFIX + "activity.no_shelter", "No shelter");
		EN.put(PREFIX + "activity.repairing", "Repairing");
		EN.put(PREFIX + "activity.out_of_the_rain", "Out of the rain");
		EN.put(PREFIX + "activity.no_bow", "No bow");
		EN.put(PREFIX + "activity.needs_chest", "Needs a chest");
		EN.put(PREFIX + "activity.at_tavern", "At the tavern");
		EN.put(PREFIX + "activity.cheerful", "Cheerful");
		EN.put(PREFIX + "rank.owner", "Owner");
		EN.put(PREFIX + "rank.steward", "Steward");
		EN.put(PREFIX + "rank.resident", "Resident");
		EN.put(PREFIX + "rank.visitor", "Visitor");
		EN.put(PREFIX + "ranks.header", "%s players \u00b7 Ranks apply at once");
		EN.put(PREFIX + "ranks.header.one", "%s player \u00b7 Ranks apply at once");
		EN.put(PREFIX + "ranks.make_steward", "Steward");
		EN.put(PREFIX + "ranks.make_resident", "Resident");
		EN.put(PREFIX + "ranks.make_visitor", "Visitor");
		EN.put(PREFIX + "ranks.transfer", "Transfer ownership");
		EN.put(PREFIX + "ranks.transfer_confirm", "Confirm: give to %s");
		EN.put(PREFIX + "ranks.transfer_confirm_tip", "Click again to give the village to %s. You become a Steward.");
		EN.put(PREFIX + "ranks.transfer_needs_member", "Make them a Resident or Steward first");
		EN.put(PREFIX + "ranks.transfer_owner_only", "Only the Owner can hand over the village");
		EN.put(PREFIX + "ranks.online", "online");
		EN.put(PREFIX + "ranks.offline", "offline");
		EN.put(PREFIX + "ranks.more", "+%s more players");
		EN.put(PREFIX + "ranks.more.one", "+%s more player");
		EN.put(PREFIX + "building.house", "House");
		EN.put(PREFIX + "building.storage", "Storage");
		EN.put(PREFIX + "building.farmhouse", "Farmhouse");
		EN.put(PREFIX + "building.lumber_camp", "Lumber Camp");
		EN.put(PREFIX + "building.kitchen", "Kitchen");
		EN.put(PREFIX + "building.builders_hut", "Builder's Hut");
		EN.put(PREFIX + "building.mine", "Mine");
		EN.put(PREFIX + "building.barracks", "Barracks");
		EN.put(PREFIX + "building.market", "Market");
		EN.put(PREFIX + "building.smithy", "Smithy");
		EN.put(PREFIX + "building.mineshaft", "Mineshaft");
		EN.put(PREFIX + "building.training_yard", "Training Yard");
		EN.put(PREFIX + "building.chopping_flag", "Chopping Flag");
		EN.put(PREFIX + "building.barn", "Barn");
		EN.put(PREFIX + "building.pen", "Pen");
		EN.put(PREFIX + "building.tavern", "Tavern");
		EN.put(PREFIX + "tab.guide", "Guide");
		EN.put(PREFIX + "guide.next", "Next: %s");
		EN.put(PREFIX + "guide.done_title", "Guide");
		EN.put(PREFIX + "guide.done", "This village can look after itself.");
		EN.put(PREFIX + "guide.chapter.hamlet", "Hamlet");
		EN.put(PREFIX + "guide.chapter.village", "Village");
		EN.put(PREFIX + "guide.chapter.town", "Town");
		EN.put(PREFIX + "guide.need.emeralds", "The village needs emeralds in the Heart before dawn.");
		EN.put(PREFIX + "guide.need.field", "The village needs a planted field by the Farmhouse.");
		EN.put(PREFIX + "guide.need.yard", "The village needs a Training Yard, or the guards gain no experience.");
		EN.put(PREFIX + "guide.tasks", "Tasks");
		EN.put(PREFIX + "guide.checked", "Done");
		EN.put(PREFIX + "guide.pick", "Click a task to see the steps.");
		for (dev.villageheart.core.guide.GuideTask task : dev.villageheart.core.guide.GuideTask.values()) {
			EN.put(PREFIX + "guide.task." + task.id(), task.title());
			EN.put(PREFIX + "guide.hint." + task.id(), task.hint());
			EN.put(PREFIX + "guide.detail." + task.id(), task.detail());
		}
	}

	/**
	 * The text for a count of {@code n}: {@code suffix + ".one"} for exactly one when the table has a singular ("1 day in the village",
	 * "1 player"), else {@code suffix} ("0 days", "2 players").
	 */
	public static String countSuffix(String suffix, long n) {
		return n == 1 && EN.containsKey(PREFIX + suffix + ".one") ? suffix + ".one" : suffix;
	}

	/** The full lang key for a suffix, checked against the table. */
	public static String key(String suffix) {
		if (!EN.containsKey(PREFIX + suffix)) throw new IllegalArgumentException("unknown Heart text: " + suffix);
		return PREFIX + suffix;
	}

	public static String english(String suffix) { return EN.get(key(suffix)); }

	/** Buildings tab: an invalid workplace never reads "Slots 1/0" (that line is also too wide for the row). */
	public static String workerSlotsSuffix(RowStatus status, int workersHere) {
		if (status == RowStatus.INVALID) return workersHere <= 0 ? "detail.none" : "detail.no_slots";
		return "detail.slots";
	}

	/**
	 * The key of what a villager is doing, for the Villagers tab and for every other place that shows a worker's status (one set of words):
	 * a missing tool names the tool of the job ("Needs axe"), "no work" may have a job-specific reason ("No trees within 32 blocks").
	 */
	public static String activityKey(ActivityKind activity, String jobId) {
		String name = activity.name().toLowerCase(java.util.Locale.ROOT);
		if (activity == ActivityKind.NEEDS_TOOL || activity == ActivityKind.MAKING_WOODEN_TOOL || activity == ActivityKind.MAKING_STONE_TOOL
				|| activity == ActivityKind.TOOL_NO_MATERIALS || activity == ActivityKind.TOOL_NO_SPACE) {
			String tool = dev.villageheart.core.worker.JobType.byId(jobId).flatMap(dev.villageheart.core.worker.JobType::tool)
					.map(t -> t.kind().id()).orElse("");
			String specific = "activity." + name + "." + tool;
			return EN.containsKey(PREFIX + specific) ? PREFIX + specific : key("activity." + name);
		}
		if (activity == ActivityKind.NO_WORK || activity == ActivityKind.AWAY_WORKING || activity == ActivityKind.SITE_UNREACHABLE
				|| activity == ActivityKind.NEEDS_FLAG) {
			String specific = "activity." + name + "." + jobId;
			return EN.containsKey(PREFIX + specific) ? PREFIX + specific : key("activity." + name);
		}
		return key("activity." + name);
	}
}
