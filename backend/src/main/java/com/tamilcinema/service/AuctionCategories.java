package com.tamilcinema.service;

import java.util.*;

/** All auction categories. The host picks one; the auction items are chosen to match it. */
public final class AuctionCategories {

    public static class Cat {
        public final String id, group, label, kind, arg, itemType, note;
        Cat(String id, String group, String label, String kind, String arg, String itemType, String note) {
            this.id = id; this.group = group; this.label = label; this.kind = kind;
            this.arg = arg; this.itemType = itemType; this.note = note;
        }
    }

    private static final List<Cat> ALL = new ArrayList<>();
    private static final Map<String, Cat> BY_ID = new HashMap<>();

    private static void add(String id, String group, String label, String kind, String arg, String itemType, String note) {
        Cat c = new Cat(id, group, label, kind, arg, itemType, note);
        ALL.add(c);
        BY_ID.put(id, c);
    }

    static {
        final String SEED = "Actors and actresses of the cinema that matches the language you pick. Edit the auction-seed files to change the names.";
        final String INDIAN = "Indian cinema only (Tamil, Telugu, Malayalam, Kannada, Hindi). " + SEED;
        final String DB = "Picked from your movie database using genres.";
        final String RULE = "Picked from your movie database using ratings, votes, revenue or title rules.";
        final String SCENE = "Movies to bid on. Pick the one you think has the best one.";

        String G1 = "Classic";
        add("MIXED", G1, "Mixed: movies + heroes + heroines", "MIXED", "", "MIXED", "Movies, heroes and heroines of the cinema you pick.");

        String G2 = "1. Actor & Actress";
        add("actor_hero", G2, "Best Hero", "PEOPLE_SEED", "hero", "ACTOR", SEED);
        add("actor_heroine", G2, "Best Heroine", "PEOPLE_SEED", "heroine", "ACTOR", SEED);
        add("actor_villain", G2, "Best Villain", "PEOPLE_SEED", "villain", "ACTOR", INDIAN);
        add("actor_comedian", G2, "Best Comedian", "PEOPLE_SEED", "comedian", "ACTOR", INDIAN);
        add("fun_mother", G2, "Best Mother", "PEOPLE_SEED", "mother", "ACTOR", INDIAN);
        add("fun_father", G2, "Best Father", "PEOPLE_SEED", "father", "ACTOR", INDIAN);

        String G3 = "2. Movie";
        add("movie_best", G3, "Best Movie", "MOVIE_ALL", "", "MOVIE", "Top rated movies.");
        add("movie_love", G3, "Best Love Movie", "MOVIE_GENRE", "Romance", "MOVIE", DB);
        add("movie_action", G3, "Best Action Movie", "MOVIE_GENRE", "Action", "MOVIE", DB);
        add("movie_comedy", G3, "Best Comedy Movie", "MOVIE_GENRE", "Comedy", "MOVIE", DB);
        add("movie_thriller", G3, "Best Thriller Movie", "MOVIE_GENRE", "Thriller", "MOVIE", DB);
        add("movie_horror", G3, "Best Horror Movie", "MOVIE_GENRE", "Horror", "MOVIE", DB);
        add("movie_family", G3, "Best Family Movie", "MOVIE_GENRE", "Family,Drama,Animation", "MOVIE", DB);
        add("movie_blockbuster", G3, "Best Blockbuster Movie", "MOVIE_METRIC", "BLOCKBUSTER", "MOVIE", "Highest revenue movies.");
        add("movie_cult", G3, "Best Cult Classic Movie", "MOVIE_METRIC", "CULT", "MOVIE", "Older, highly rated, well voted movies.");
        add("movie_feelgood", G3, "Best Feel-Good Movie", "MOVIE_METRIC", "FEELGOOD", "MOVIE", "Comedy, romance, family or musical with good ratings.");

        String G4 = "3. Unique";
        final String THEME = "Picked from your movie database using genres and review scores. ";
        add("uniq_mind", G4, "Mind-Blowing Movies", "MOVIE_THEME", "mind_blowing", "MOVIE", THEME + "Mystery, sci-fi, thriller and fantasy movies that reviewers love.");
        add("uniq_goose", G4, "Goosebumps Movies", "MOVIE_THEME", "goosebumps", "MOVIE", THEME + "Intense thrillers, horror and action that reviewers love.");
        add("uniq_ending", G4, "Perfect Endings", "MOVIE_THEME", "perfect_endings", "MOVIE", "Approximate: we cannot read endings, so these are the best reviewed drama, thriller, mystery, romance and war movies.");
        add("uniq_dark", G4, "Dark Stories", "MOVIE_THEME", "dark_stories", "MOVIE", THEME + "Crime, war, horror and mystery, never comedy or family.");
        add("uniq_psych", G4, "Psychological", "MOVIE_THEME", "psychological", "MOVIE", THEME + "Thrillers mixed with mystery, drama, horror or sci-fi.");
        add("uniq_visual", G4, "Visual Masterpieces", "MOVIE_THEME", "visual", "MOVIE", "Approximate: we cannot see visuals, so these are well reviewed fantasy, sci-fi, adventure, animation, history and war movies.");

        String G5 = "4. Special & Fun";
        add("fun_interval", G5, "Best Interval Block", "MOVIE_ALL", "", "MOVIE", SCENE);
        add("fun_climax", G5, "Best Climax", "MOVIE_ALL", "", "MOVIE", SCENE);
        add("fun_twist", G5, "Best Twist", "MOVIE_ALL", "", "MOVIE", SCENE);
        add("fun_intro", G5, "Best Intro Scene", "MOVIE_ALL", "", "MOVIE", SCENE);

        String G6 = "5. Challenge";
        add("ch_100cr", G6, "100 Crore Movie", "MOVIE_METRIC", "HUNDRED_CR", "MOVIE", "Revenue about 12 million USD or more (about 100 crore rupees). " + RULE);
        add("ch_highest", G6, "Highest Collection Movie", "MOVIE_METRIC", "HIGHEST_COLLECTION", "MOVIE", "Highest revenue first.");
        add("ch_debut_movie", G6, "Best Debut Movie", "MOVIE_METRIC", "DEBUT", "MOVIE", "Movies by directors with only one film in your database.");
        add("ch_remake", G6, "Best Remake Movie", "MOVIE_METRIC", "REMAKE", "MOVIE", "Approximate: looks for the word remake in the description.");
        add("ch_sequel", G6, "Best Sequel", "MOVIE_METRIC", "SEQUEL", "MOVIE", "Approximate: looks for part numbers in the title.");
        add("ch_franchise", G6, "Best Franchise", "MOVIE_METRIC", "SEQUEL", "MOVIE", "Approximate: looks for part numbers in the title.");
        add("ch_flop_good", G6, "Best Flop but Good Movie", "MOVIE_METRIC", "FLOP_GOOD", "MOVIE", "Good ratings but revenue below budget.");
        add("ch_underrated", G6, "Best Underrated Movie", "MOVIE_METRIC", "UNDERRATED", "MOVIE", "Good ratings, fewer votes.");
        add("ch_multistarrer", G6, "Best Multi-Starrer", "MOVIE_METRIC", "MULTISTAR", "MOVIE", "Movies with 3 or more stars in your database.");
    }

    public static boolean exists(String id) { return id != null && BY_ID.containsKey(id); }

    public static Cat get(String id) {
        Cat c = id == null ? null : BY_ID.get(id);
        return c != null ? c : BY_ID.get("MIXED");
    }

    /** Groups for the category picker on the create page. */
    public static List<Map<String, Object>> grouped() {
        Map<String, List<Map<String, String>>> groups = new LinkedHashMap<>();
        for (Cat c : ALL) {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("id", c.id);
            item.put("label", c.label);
            item.put("note", c.note);
            groups.computeIfAbsent(c.group, k -> new ArrayList<>()).add(item);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, String>>> e : groups.entrySet()) {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("group", e.getKey());
            g.put("items", e.getValue());
            out.add(g);
        }
        return out;
    }

    private AuctionCategories() {}
}
