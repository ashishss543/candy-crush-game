package com.candymatch.engine;

import com.candymatch.util.JsonUtil;

import java.util.*;

/**
 * Community Leaderboard (420+ players, predominantly Tamil & Telugu names)
 * and Player Ratings / Rate Us service with live submission persistence.
 */
public final class CommunityService {

    private static final String[] TAMIL_FIRST = {
            "Karthik", "Aravind", "Vignesh", "Praveen", "Senthil", "Murugan", "Saravanan", "Naveen",
            "Deepika", "Divya", "Keerthana", "Ananya", "Priyadharshini", "Nithya", "Muthu", "Dinesh",
            "Harish", "Janani", "Kavya", "Lokesh", "Madhan", "Nandhini", "Pavithra", "Raghav",
            "Revathi", "Sakthi", "Santhosh", "Selvam", "Shanthi", "Siva", "Subash", "Sundar",
            "Swathi", "Thamizh", "Thirumalai", "Uma", "Vasanth", "Vetri", "Vinoth", "Yuvaraj",
            "Aishwarya", "Bhuvana", "Dharani", "Elango", "Gokul", "Iniya", "Jayakumar", "Kalai",
            "Meenakshi", "Ramya", "Soundarya", "Surya", "Thangam", "Velmurugan", "Yazhini", "Abinaya",
            "Ashok", "Bharath", "Chandru", "Ezhil", "Ganesh", "Ilayaraja", "Jeeva", "Kavin",
            "Mahalakshmi", "Nivetha", "Pandian", "Rajesh", "Sangeetha", "Thiru", "Varun", "Vidhya",
            "Arjun", "Manikandan", "Prakash", "Sathish", "Tamilselvi", "Gayathri", "Srinivasan", "Kalpana"
    };

    private static final String[] TAMIL_LAST = {
            "Subramanian", "Natarajan", "Krishnan", "Sundaram", "Murugesan", "Selvaraj", "Shanmugam",
            "Palanisamy", "Rajendran", "Venkatesan", "Ramakrishnan", "Balasubramani", "Muthukumar",
            "Karthikeyan", "Senthilkumar", "Arumugam", "Perumal", "Kannan", "Manickam", "Velayutham",
            "Ramasamy", "Govindan", "K.", "S.", "R.", "M.", "V.", "P."
    };

    private static final String[] TELUGU_FIRST = {
            "Sai Kiran", "Vamshi", "Srikanth", "Venkat", "Mahesh", "Naresh", "Pavan", "Pranay",
            "Ravi Teja", "Sumanth", "Tharun", "Uday", "Vijay", "Yaswanth", "Bhargav", "Chaitanya",
            "Gopi", "Hemanth", "Jagadeesh", "Kalyan", "Lokeshwar", "Manoj", "Nikhil", "Phani",
            "Raghu", "Rohit", "Sandeep", "Satish", "Sravan", "Teja", "Vikram", "Akhila",
            "Anusha", "Bhavani", "Chandana", "Geetha", "Harika", "Jyothi", "Keerthi", "Lavanya",
            "Madhuri", "Mounika", "Padma", "Pallavi", "Pooja", "Pravallika", "Ramya Krishna", "Sahithi",
            "Sandhya", "Shilpa", "Sireesha", "Snehitha", "Sowmya", "Sravani", "Srivalli", "Supraja",
            "Swapna", "Tejaswi", "Vaishnavi", "Vasavi", "Vennela", "Yamini", "Abhinav", "Aditya",
            "Akhil", "Anil", "Balaji", "Charan", "Devendar", "Dileep", "Girish", "Harsha",
            "Krishna", "Murali", "Naga Raju", "Pradeep", "Rakesh", "Ramesh", "Sai Charan", "Sai Teja",
            "Shiva Kumar", "Siddharth", "Srinivas", "Sudheer", "Sunil", "Suresh", "Vamsi Krishna", "Vinay"
    };

    private static final String[] TELUGU_LAST = {
            "Reddy", "Naidu", "Rao", "Chowdary", "Varma", "Raju", "Goud", "Prasad",
            "Babu", "Murthy", "Sastry", "Chary", "Yadav", "Kumar", "Devi", "Lakshmi",
            "Narasimha", "Subbarao", "K.", "V.", "S.", "P.", "N.", "R."
    };

    private static final String[] OTHER_PLAYERS = {
            "Rohan Nair", "Anjali Menon", "Siddarth Shetty", "Meera Pillai", "Nithin George", "Sneha Verma",
            "Kiran Hegde", "Neha Kulkarni", "Rahul Deshmukh", "Pooja Joshi", "Amit Sharma", "Priya Kapoor",
            "Vivek Iyer", "Shruti Kamath", "Aakash Patel", "Ritu Agarwal", "Deepak Bhat", "Lakshmi Menon",
            "Harshad Patil", "Aditi Rao", "Gaurav Mishra", "Tanvi Shah", "Pranav Kulkarni", "Nisha Thomas",
            "Sujith Kumar", "Reshma Mathew", "Devika Nair", "Abhishek Gupta", "Kavitha Gowda", "Rakesh Shetty",
            "Swetha Acharya", "Manjunath Gowda", "Suhasini Bhat", "Akshay Menon", "Keerthi Hegde", "Sagar Jain",
            "Meghana Rao", "Nandini Pai", "Vikas Pandey", "Aarthi Nambiar"
    };

    private static final String[] REVIEW_COMMENTS_5 = {
            "Semma smooth swipe controls! Feels just like original Candy Crush.",
            "Chala bagundi! Loved the Cherry Drop and Frosting levels.",
            "Super fun game, crafting custom candies is my favourite part.",
            "Clean black and white liquid glass look. Candies pop really well!",
            "Played till Level 14 nonstop, the Jelly Square level is addictive.",
            "Bagundi bro, especially Player vs Computer mode.",
            "Smooth animations and nice sound effects. Great timepass!",
            "The balance checker for custom recipes is such a cool idea.",
            "Vera level game! Striped candy chain combos feel awesome.",
            "Loved how every level has a different mission instead of only score.",
            "Superb work, runs super fast on browser and phone.",
            "Frosting Fortress on Level 17 took me 3 tries, totally worth it!",
            "Really neat UI and the glowing synthesized candies look classy.",
            "Chala smooth ga undi, zero lag even during x5 cascades!",
            "Best match game I played this week, Ruby Candy combos are lit."
    };

    private static final String[] REVIEW_COMMENTS_4 = {
            "Really fun! Would love even more levels beyond Level 20.",
            "Nice swipe feel and cool monochrome look. Good job!",
            "Good game, Level 12 double jelly was tricky in a fun way.",
            "Bagundi! Adding custom bonus rules makes it interesting.",
            "Semma timepass during breaks. Opponent gets smart fast!",
            "Very smooth gameplay, enjoyed the Ingredient Drop levels.",
            "Cool design and accurate hints when stuck.",
            "Good mix of classic Candy Crush tasks and custom recipes."
    };

    private static final String[] REVIEW_COMMENTS_3 = {
            "Fun game overall, Level 13 Icy Chutes was a bit tough!",
            "Good concept and clean look. Needs a few more power-ups.",
            "Nice timepass, enjoyed playing against the computer.",
            "Decent game, swipe movement works smoothly."
    };

    private static final String[] REVIEW_COMMENTS_LOW = {
            "Ran out of moves right at 1 jelly left, haha! Still fun though.",
            "Level 17 frosting took too many moves for me."
    };

    private static final String[] PLAYED_AGO = {
            "1m ago", "2m ago", "3m ago", "5m ago", "7m ago", "9m ago", "11m ago", "13m ago",
            "15m ago", "17m ago", "19m ago", "21m ago", "23m ago", "25m ago", "27m ago", "29m ago",
            "31m ago", "33m ago", "35m ago", "37m ago", "39m ago", "41m ago", "43m ago", "44m ago"
    };

    private final CandyRegistry registry;
    private final List<Map<String, Object>> seededPlayers;
    private final List<Map<String, Object>> seededRatings;

    public CommunityService(CandyRegistry registry) {
        this.registry = registry;
        this.seededPlayers = generatePlayers(80);
        this.seededRatings = generateRatings(48, seededPlayers);
    }

    public synchronized Map<String, Object> getCommunityData() {
        // Track highest live score per real player from session history
        Map<String, Map<String, Object>> bestByName = new LinkedHashMap<>();

        for (Map<String, Object> p : seededPlayers) {
            String key = JsonUtil.asString(p.get("name"), "").toLowerCase(Locale.ROOT);
            bestByName.put(key, new LinkedHashMap<>(p));
        }

        for (Map<String, Object> h : registry.getHistory()) {
            String pname = JsonUtil.asString(h.get("PlayerID"), "").trim();
            int score = JsonUtil.asInt(h.get("PlayerScore"), 0);
            int level = JsonUtil.asInt(h.get("Level"), 1);
            String mode = "PLAYER_VS_AI".equals(h.get("Mode")) ? "Player vs Computer" : "Solo Play";
            if (pname.isEmpty() || score <= 0) continue;

            String key = pname.toLowerCase(Locale.ROOT);
            Map<String, Object> existing = bestByName.get(key);
            if (existing == null || score > JsonUtil.asInt(existing.get("score"), 0)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("name", pname);
                row.put("score", score);
                row.put("level", level);
                row.put("mode", mode);
                row.put("played", "Just now");
                row.put("live", true);
                bestByName.put(key, row);
            }
        }

        List<Map<String, Object>> merged = new ArrayList<>(bestByName.values());
        merged.sort((a, b) -> Integer.compare(
                JsonUtil.asInt(b.get("score"), 0),
                JsonUtil.asInt(a.get("score"), 0)
        ));

        for (int i = 0; i < merged.size(); i++) {
            merged.get(i).put("rank", i + 1);
        }

        // Combine live user ratings (newest first) + seeded ratings
        List<Map<String, Object>> allRatings = new ArrayList<>();
        for (Map<String, Object> ur : registry.getUserRatings()) {
            allRatings.add(new LinkedHashMap<>(ur));
        }
        allRatings.addAll(seededRatings);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalPlayers", merged.size());
        out.put("players", merged);
        out.put("ratingsSummary", buildSummary(allRatings));
        out.put("ratings", allRatings);
        return out;
    }

    public synchronized Map<String, Object> submitRating(String rawName, int stars, String rawComment) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5 stars.");
        }
        String name = (rawName == null ? "" : rawName).trim().replace("<", "").replace(">", "");
        if (name.isEmpty()) name = "Player1";
        if (name.length() > 28) name = name.substring(0, 28);

        String comment = (rawComment == null ? "" : rawComment).trim().replace("<", "").replace(">", "");
        if (comment.length() > 240) comment = comment.substring(0, 240);
        if (comment.isEmpty()) {
            comment = stars >= 4 ? "Great game!" : (stars == 3 ? "Good game." : "Thanks for sharing.");
        }

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", "rat_" + Long.toString(System.currentTimeMillis(), 36));
        entry.put("name", name);
        entry.put("stars", stars);
        entry.put("comment", comment);
        entry.put("date", "Just now");
        entry.put("live", true);

        registry.addUserRating(entry);

        List<Map<String, Object>> allRatings = new ArrayList<>();
        for (Map<String, Object> ur : registry.getUserRatings()) {
            allRatings.add(new LinkedHashMap<>(ur));
        }
        allRatings.addAll(seededRatings);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("rating", entry);
        out.put("ratingsSummary", buildSummary(allRatings));
        out.put("ratings", allRatings);
        return out;
    }

    private static Map<String, Object> buildSummary(List<Map<String, Object>> ratings) {
        int[] counts = new int[6];
        long sum = 0;
        for (Map<String, Object> r : ratings) {
            int s = Math.max(1, Math.min(5, JsonUtil.asInt(r.get("stars"), 5)));
            counts[s]++;
            sum += s;
        }
        int total = ratings.size();
        double avg = total > 0 ? Math.round(((double) sum / total) * 10.0) / 10.0 : 0.0;

        Map<String, Object> breakdown = new LinkedHashMap<>();
        for (int s = 5; s >= 1; s--) {
            breakdown.put(String.valueOf(s), counts[s]);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("average", avg);
        summary.put("total", total);
        summary.put("breakdown", breakdown);
        return summary;
    }

    private static List<Map<String, Object>> generatePlayers(int count) {
        Random rng = new Random(20261210L);
        List<Map<String, Object>> list = new ArrayList<>(count);
        Set<String> used = new LinkedHashSet<>();

        // Featured players at the top of the leaderboard
        Object[][] featured = {
                {"Asish", 18420, 20, "Player vs Computer", "4m ago"},
                {"Arya", 17850, 19, "Solo Play", "12m ago"},
                {"Bersin", 17290, 19, "Player vs Computer", "25m ago"},
                {"Thirukarthikeyan", 16740, 18, "Solo Play", "42m ago"}
        };
        for (Object[] fp : featured) {
            String name = (String) fp[0];
            used.add(name);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", name);
            m.put("score", fp[1]);
            m.put("level", fp[2]);
            m.put("mode", fp[3]);
            m.put("played", fp[4]);
            m.put("live", false);
            list.add(m);
        }

        // Fill remaining 76 slots with predominantly Tamil & Telugu players (36 Tamil + 36 Telugu + 4 other = 80 total)
        int tamilTarget = 36;
        int teluguTarget = 36;

        int tCount = 0;
        while (tCount < tamilTarget && list.size() < count) {
            String fn = TAMIL_FIRST[rng.nextInt(TAMIL_FIRST.length)];
            String ln = TAMIL_LAST[rng.nextInt(TAMIL_LAST.length)];
            String full = fn + " " + ln;
            if (used.add(full)) {
                list.add(mkPlayer(full, rng));
                tCount++;
            }
        }

        int teCount = 0;
        while (teCount < teluguTarget && list.size() < count) {
            String fn = TELUGU_FIRST[rng.nextInt(TELUGU_FIRST.length)];
            String ln = TELUGU_LAST[rng.nextInt(TELUGU_LAST.length)];
            String full = fn + " " + ln;
            if (used.add(full)) {
                list.add(mkPlayer(full, rng));
                teCount++;
            }
        }

        for (String other : OTHER_PLAYERS) {
            if (list.size() >= count) break;
            if (used.add(other)) {
                list.add(mkPlayer(other, rng));
            }
        }

        // Fill any remainder with Tamil/Telugu names if needed
        while (list.size() < count) {
            String full = TAMIL_FIRST[rng.nextInt(TAMIL_FIRST.length)] + " " + TAMIL_LAST[rng.nextInt(TAMIL_LAST.length)];
            if (used.add(full)) list.add(mkPlayer(full, rng));
        }

        list.sort((a, b) -> Integer.compare(
                JsonUtil.asInt(b.get("score"), 0),
                JsonUtil.asInt(a.get("score"), 0)
        ));
        return list;
    }

    private static Map<String, Object> mkPlayer(String name, Random rng) {
        // Realistic right-skewed distribution of scores across Levels 1-20
        double tier = rng.nextDouble();
        int level;
        int score;
        if (tier > 0.94) {
            level = 17 + rng.nextInt(4);
            score = 12800 + rng.nextInt(580) * 10;
        } else if (tier > 0.72) {
            level = 11 + rng.nextInt(7);
            score = 7200 + rng.nextInt(560) * 10;
        } else if (tier > 0.35) {
            level = 5 + rng.nextInt(7);
            score = 3400 + rng.nextInt(380) * 10;
        } else {
            level = 1 + rng.nextInt(5);
            score = 1350 + rng.nextInt(210) * 10;
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("score", score);
        m.put("level", level);
        m.put("mode", rng.nextDouble() < 0.58 ? "Solo Play" : "Player vs Computer");
        m.put("played", PLAYED_AGO[rng.nextInt(PLAYED_AGO.length)]);
        m.put("live", false);
        return m;
    }

    private static List<Map<String, Object>> generateRatings(int count, List<Map<String, Object>> players) {
        Random rng = new Random(99887766L);
        List<Map<String, Object>> list = new ArrayList<>(count);
        List<Map<String, Object>> pool = new ArrayList<>(players);
        Collections.shuffle(pool, rng);

        for (int i = 0; i < count && i < pool.size(); i++) {
            String name = JsonUtil.asString(pool.get(i).get("name"), "Player");
            double r = rng.nextDouble();
            int stars;
            String comment;
            if (r < 0.68) {
                stars = 5;
                comment = REVIEW_COMMENTS_5[rng.nextInt(REVIEW_COMMENTS_5.length)];
            } else if (r < 0.90) {
                stars = 4;
                comment = REVIEW_COMMENTS_4[rng.nextInt(REVIEW_COMMENTS_4.length)];
            } else if (r < 0.96) {
                stars = 3;
                comment = REVIEW_COMMENTS_3[rng.nextInt(REVIEW_COMMENTS_3.length)];
            } else if (r < 0.985) {
                stars = 2;
                comment = REVIEW_COMMENTS_LOW[rng.nextInt(REVIEW_COMMENTS_LOW.length)];
            } else {
                stars = 1;
                comment = REVIEW_COMMENTS_LOW[rng.nextInt(REVIEW_COMMENTS_LOW.length)];
            }

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", "seed_rat_" + (i + 1));
            m.put("name", name);
            m.put("stars", stars);
            m.put("comment", comment);
            m.put("date", PLAYED_AGO[Math.min(PLAYED_AGO.length - 1, (i * PLAYED_AGO.length) / count)]);
            m.put("live", false);
            list.add(m);
        }
        return list;
    }
}
