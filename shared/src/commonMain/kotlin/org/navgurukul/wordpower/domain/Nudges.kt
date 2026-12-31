package org.navgurukul.wordpower.domain


/** One daily reminder: the notification's title and text. */
data class Nudge(val title: String, val body: String)

/** What a reminder can mention about the learner today. */
data class NudgeFacts(
    /** Current streak in days (0 when it has lapsed). */
    val streak: Int,
    /** Words due for review now. */
    val due: Int,
    /** Today's word of the day, if there is one. */
    val word: String?,
    /** Words learned so far. */
    val learned: Int,
)

/**
 * The pool of daily reminder messages, and the order they come in.
 *
 * Every message is shown once before any comes back: the pool is shuffled into a fresh order each
 * round, so a learner sees each one about once every five months. A message that names a fact the
 * learner doesn't have yet (a streak, words due, a word of the day) is passed over that round.
 *
 * Placeholders: {streak} (needs a streak of 2 or more), {due_words} such as "1 word" or "6 words"
 * (needs words due), {word} (needs a word of the day), {learned} (needs 5 or more words learned).
 * The English is kept simple on purpose: the people reading it are learning English.
 */
object Nudges {
    val pool: List<Nudge> = listOf(
        // Quick and easy
        Nudge("Just 5 minutes", "That's all your words need today. Tap to start."),
        Nudge("Got 5 minutes?", "Your English is waiting. A quick round is enough."),
        Nudge("One small step", "A few words a day becomes a lot of words in a year."),
        Nudge("Quick round?", "Shorter than a cup of chai. Let's practise."),
        Nudge("Tiny habit, big change", "5 minutes of words today. Your future self says thank you."),
        Nudge("Before you scroll…", "Give 5 minutes to your English first. Then scroll away!"),
        Nudge("Short and sweet", "A quick practice now keeps your words fresh."),
        Nudge("Easy win today", "Open Word Power, answer a few words, done. 🎉"),
        Nudge("Your daily dose", "Of English words. No sugar needed. 😄"),
        Nudge("Five minutes, five words", "That's a good deal. Shall we?"),
        Nudge("Less than one song", "A practice round is shorter than your favourite song. 🎵"),
        Nudge("Small effort, big reward", "Every word you practise today stays with you longer."),
        Nudge("Practice o'clock ⏰", "It's word time! Just a few minutes."),
        Nudge("Ready, set, words!", "Your quick daily practice is ready."),
        Nudge("No pressure", "Even one short round today helps. Tap to begin."),

        // Memory and learning science
        Nudge("Your brain is ready", "This is the perfect time to see your words again."),
        Nudge("Remember it for longer", "Seeing a word again at the right time makes it stick."),
        Nudge("Don't let them slip away", "Words fade if we don't use them. Catch them today!"),
        Nudge("Memory muscle 💪", "Train it a little every day, like a gym for words."),
        Nudge("Practice makes permanent", "A few minutes today locks your words in."),
        Nudge("Your words miss you", "They are waiting for you to say hello again. 👋"),
        Nudge("Right on time", "Today is the best day to review. Tomorrow will be harder."),
        Nudge("The secret? Every day", "Little practice every day beats a lot once a week."),
        Nudge("Plant the words 🌱", "Water them today and watch your English grow."),
        Nudge("Sleep on it", "Practise now, and your brain keeps working on the words while you sleep."),
        Nudge("Keep the words warm", "A quick review stops them from going cold. 🔥"),
        Nudge("Brick by brick 🧱", "Every word builds your English house. Add a few today."),
        Nudge("Slow and steady", "Wins the race. Your daily practice is ready. 🐢"),
        Nudge("Drop by drop 💧", "Little drops fill the pot. A few words today."),
        Nudge("Learn it, then keep it", "Learning is half the job. Remembering is the other half."),

        // Encouraging
        Nudge("You're getting better", "Every day you practise, your English grows. Keep going!"),
        Nudge("Proud of you", "Learning a new language is brave. Let's keep it going today."),
        Nudge("You can do this", "One short practice. You've got this. 💪"),
        Nudge("Future you says thanks", "The English you practise today helps you tomorrow."),
        Nudge("Show up for yourself", "5 minutes today is a gift to your future."),
        Nudge("Every expert started here", "With one word at a time. Your turn today."),
        Nudge("Your dream needs words", "Job, studies, travel: good English opens doors. 🚪"),
        Nudge("Confidence is built daily", "Each word you know makes speaking easier."),
        Nudge("Speak with power", "Strong words make strong sentences. Practise a few today."),
        Nudge("Big goals, small steps", "Today's step is a short word practice."),
        Nudge("Believe in your English", "You know more than you think. Let's add a little more."),
        Nudge("One day at a time", "That's how fluent speakers are made."),
        Nudge("Keep climbing ⛰️", "Every practice takes you one step higher."),
        Nudge("You started for a reason", "Remember why? Let's take one more step today."),
        Nudge("Champion mindset 🏆", "Champions practise even on ordinary days. Like today."),

        // Fun and playful
        Nudge("Knock knock 🚪", "Who's there? Your English words! Let them in."),
        Nudge("Word alert! 🚨", "Some words are asking for you. Tap to meet them."),
        Nudge("Psst… 🤫", "Your words told me they want to see you today."),
        Nudge("Calling all word lovers", "That's you! Practice time."),
        Nudge("Breaking news 📰", "Local learner gets smarter in 5 minutes. Could be you!"),
        Nudge("Word party 🎉", "Your words are ready. Don't be late!"),
        Nudge("Game time 🎮", "Can you get every word right today? Let's see."),
        Nudge("Challenge accepted?", "Beat your own score in today's practice. 🎯"),
        Nudge("Your words are bored", "Give them something to do. Practise them! 😄"),
        Nudge("Spot the word 🔍", "Quick quiz! How many do you remember today?"),
        Nudge("Level up! 🆙", "Today's practice gives your English an upgrade."),
        Nudge("Pop quiz! ✏️", "Don't worry, it's a friendly one. Tap to start."),
        Nudge("Word Power, activate! ⚡", "Your daily power-up is ready."),
        Nudge("Plot twist 🌀", "Today you learn a word you'll use tomorrow."),
        Nudge("A word walks into a phone…", "…and waits for you to practise it. Tap!"),

        // Indian everyday life
        Nudge("Chai and words ☕", "Sip your chai and learn a few English words."),
        Nudge("Cricket tip 🏏", "Practice in the nets wins matches. Practice in English wins conversations."),
        Nudge("Bus or train ride?", "Perfect time for a quick word practice. 🚌"),
        Nudge("Waiting somewhere?", "Turn waiting time into learning time. 5 minutes!"),
        Nudge("Lunch break? 🍛", "A few words with your lunch. Tasty and smart."),
        Nudge("Like your daily rice 🍚", "English is best in small daily portions."),
        Nudge("Bollywood moment 🎬", "Every hero practises before the big scene. So can you."),
        Nudge("Commute = classroom", "Your phone can be a tiny English teacher on the way."),
        Nudge("Daily riyaz 🎶", "Musicians practise every day. Words need riyaz too."),
        Nudge("Like a daily walk 🚶", "A little every day keeps your English healthy."),
        Nudge("Monsoon of words 🌧️", "Let a few new words rain on you today."),
        Nudge("Your English tiffin 🍱", "Packed and ready. Open it for a quick practice."),
        Nudge("Six, not out! 🏏", "Hit a few words out of the park today."),
        Nudge("Before the next reel…", "One quick round of words. Then enjoy!"),
        Nudge("Talk to the world 🌏", "Every word you learn helps you talk to more people."),

        // Speaking and using words
        Nudge("Say it out loud 🗣️", "Practise today, then use one word in a real sentence."),
        Nudge("Use it or lose it", "Practise your words and try one in a talk today."),
        Nudge("Your interview helper", "Good words make good answers. Practise a few today."),
        Nudge("Write better messages", "Stronger words make your messages shine. ✨"),
        Nudge("Speak like you mean it", "Knowing the right word makes you sound sure."),
        Nudge("From learning to speaking", "Each word you practise is one you can say with confidence."),
        Nudge("Find the right word", "Practise today, and next time the word will be ready."),
        Nudge("Impress someone today", "Use one new English word in a chat. Practise first!"),
        Nudge("Words open doors 🔑", "The more words you know, the more doors open."),
        Nudge("No more 'umm…'", "Practise your words so they come quickly when you speak."),

        // Gentle check-ins
        Nudge("Hello again 👋", "Your words are here when you're ready."),
        Nudge("A gentle reminder", "Today's practice is waiting. Only a few minutes."),
        Nudge("Missing you!", "Come back for a quick round. Your words are waiting."),
        Nudge("Still there?", "Your English journey is paused. Tap to continue."),
        Nudge("Busy day?", "Even 2 minutes of practice counts. Try one round."),
        Nudge("Long day? 😌", "Relax with a few easy words. It feels good to learn."),
        Nudge("Take a small break", "And spend it with your English words."),
        Nudge("Quick hello from Word Power", "A short practice is ready for you."),
        Nudge("It's not too late today", "There's still time for your practice. Go!"),
        Nudge("Fresh start 🌅", "New day, new words. Ready?"),
        Nudge("Today counts", "Make today a practice day. It only takes a few minutes."),
        Nudge("Your corner of calm 🧘", "A few quiet minutes with your words."),

        // Curiosity
        Nudge("Did you know? 🤔", "Most English conversation uses just a few thousand words. You're building yours."),
        Nudge("Fun fact 💡", "Your brain remembers better when you test yourself. That's what today's practice does."),
        Nudge("Curious mind? 🧠", "Learn something new in English today."),
        Nudge("Guess the word", "Can you remember what your words mean? Find out now."),
        Nudge("Mystery word 🕵️", "Practise today to see which words you really know."),
        Nudge("A new word is waiting", "Who knows? It could be your new favourite."),
        Nudge("Word collector 📚", "Add a few more to your collection today."),
        Nudge("Treasure hunt 💎", "New words are like gems. Find a few today."),
        Nudge("Explore English 🧭", "Every word is a small adventure."),
        Nudge("What will you learn today?", "Open Word Power and find out."),

        // Streak
        Nudge("🔥 {streak}-day streak!", "Keep the fire burning. Practise today."),
        Nudge("Don't break the chain ⛓️", "You've practised {streak} days in a row. Make it one more!"),
        Nudge("{streak} days strong 💪", "Your streak is waiting for today's practice."),
        Nudge("Protect your streak 🛡️", "{streak} days of hard work. A quick round keeps it safe."),
        Nudge("Streak check 🔥", "{streak} days and counting. Let's add today!"),
        Nudge("On fire! 🔥", "A {streak}-day streak is amazing. Keep it alive today."),
        Nudge("Your streak needs you", "{streak} days in a row! Today makes it even better."),
        Nudge("Look how far you've come", "{streak} days of practice. Don't stop now!"),
        Nudge("Habit unlocked 🔓", "{streak} days of English. Keep going today."),
        Nudge("Keep the run going 🏃", "Your {streak}-day run is still on. Just one practice today."),
        Nudge("Not today, streak-breaker!", "Save your {streak}-day streak with a quick round. 😄"),
        Nudge("Consistency champion 👑", "{streak} days straight. Today is next!"),

        // Words due
        Nudge("Words are ready ✅", "{due_words} ready to review. A few minutes is enough."),
        Nudge("Review time 📝", "You have {due_words} to look at again today."),
        Nudge("Perfect timing ⏱️", "{due_words} at the best moment to review. Don't miss it!"),
        Nudge("Your review is ready", "{due_words} waiting. Let's keep them strong."),
        Nudge("Quick review?", "Just {due_words} today. You can do it fast."),
        Nudge("Catch them now 🎣", "{due_words} to catch today, before you forget."),
        Nudge("Refresh your memory", "{due_words} to refresh today. Tap to start."),
        Nudge("Line up ready 📋", "{due_words} lined up for you. Go!"),
        Nudge("Time to strengthen", "Make {due_words} stronger with a quick round."),
        Nudge("Words at the door 🚪", "{due_words} knocking. Let them in!"),

        // Word of the day
        Nudge("Word of the day: {word}", "Do you remember what it means? Tap to check."),
        Nudge("Today's word: {word} ✨", "Try to use it in a sentence today."),
        Nudge("Can you use '{word}'?", "Make a sentence with it today. Practise first!"),
        Nudge("Spotlight on '{word}' 🔦", "Today's word is waiting for you."),
        Nudge("'{word}' says hi 👋", "It's your word of the day. Come and practise."),
        Nudge("Remember '{word}'?", "Say it out loud three times. Then practise more words."),
        Nudge("Your word today: {word}", "Open Word Power to hear it and see it used."),
        Nudge("One word to own: {word}", "Make it yours today. 💪"),
        Nudge("Word of the day 🌟", "'{word}'. Do you know it well? Find out."),
        Nudge("'{word}' + you = 🤝", "Spend a minute with today's word."),

        // Progress
        Nudge("{learned} words and counting!", "Look how many you know. Add a few more today."),
        Nudge("You know {learned} words 📚", "That's real progress. Keep going today."),
        Nudge("{learned} words strong 💪", "Every practice makes them stronger."),
        Nudge("Your word bank: {learned} 🏦", "Make a deposit today. A few words is enough."),
        Nudge("{learned} words learned!", "Imagine where you'll be next month. Practise today."),
        Nudge("Growing every day 🌳", "{learned} words so far. Let's grow a little more."),
        Nudge("Don't forget your {learned}", "Keep the words you learned. A quick review helps."),
        Nudge("Look at you go! 🚀", "{learned} words learned. Ready for more?"),
    )

    /** The order of the pool in round [round]: every index once, shuffled the same way each time. */
    fun order(round: Int, size: Int = pool.size): IntArray {
        val a = IntArray(size) { it }
        val r = JavaRandom(round * 7919L + 17)
        for (i in size - 1 downTo 1) { val j = r.nextInt(i + 1); val t = a[i]; a[i] = a[j]; a[j] = t }
        return a
    }

    fun usable(n: Nudge, f: NudgeFacts): Boolean {
        val t = n.title + n.body
        return ("{streak}" !in t || f.streak >= 2) &&
            ("{due_words}" !in t || f.due > 0) &&
            ("{word}" !in t || !f.word.isNullOrBlank()) &&
            ("{learned}" !in t || f.learned >= 5)
    }

    fun fill(n: Nudge, f: NudgeFacts): Nudge {
        fun s(x: String) = x
            .replace("{streak}", f.streak.toString())
            .replace("{due_words}", if (f.due == 1) "1 word" else "${f.due} words")
            .replace("{word}", f.word.orEmpty())
            .replace("{learned}", f.learned.toString())
        return Nudge(s(n.title), s(n.body))
    }

    /**
     * The message at position [pos] in the endless sequence of rounds, skipping messages that
     * don't fit [f]. Returns it and the position to start from next time.
     */
    fun pick(pos: Int, f: NudgeFacts): Pair<Nudge, Int> {
        val size = pool.size
        var p = maxOf(0, pos)
        repeat(size * 2) {
            val round = p / size
            val i = order(round)[p % size]
            // Don't show the same message twice in a row across the join between two rounds.
            val repeatAtJoin = p % size == 0 && round > 0 && order(round - 1)[size - 1] == i
            p++
            if (!repeatAtJoin && usable(pool[i], f)) return fill(pool[i], f) to p
        }
        return pool[0] to p // unreachable: the pool has plenty of messages that need no facts
    }
}

/**
 * java.util.Random's generator, so every phone shuffles the reminder messages the same way it always has
 * (the order is part of what [Nudges.pick] remembers between days).
 */
internal class JavaRandom(seed: Long) {
    private var s = (seed xor 0x5DEECE66DL) and MASK

    private fun next(bits: Int): Int {
        s = (s * 0x5DEECE66DL + 0xBL) and MASK
        return (s ushr (48 - bits)).toInt()
    }

    fun nextInt(bound: Int): Int {
        require(bound > 0)
        var r = next(31)
        val m = bound - 1
        if (bound and m == 0) return ((bound.toLong() * r.toLong()) shr 31).toInt()
        var u = r
        while (true) {
            r = u % bound
            if (u - r + m >= 0) return r
            u = next(31)
        }
    }

    private companion object { const val MASK = (1L shl 48) - 1 }
}
