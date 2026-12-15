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
        final String SEED = "Names of the cinema that matches the language you pick (Tamil, other South Indian, Bollywood, Hollywood). Edit the auction-seed files to change them.";
        final String DB = "Picked from your movie database using genres.";
        final String RULE = "Picked from your movie database using ratings, votes, revenue or title rules.";
        final String SCENE = "Movies to bid on. Pick the one you think has the best one.";

        String G1 = "Classic";
        add("MIXED", G1, "Mixed: movies + actors + directors", "MIXED", "", "MIXED", "A bit of everything.");

        String G2 = "1. Actor & Actress";
        add("actor_hero", G2, "Best Hero", "PEOPLE_SEED", "hero", "ACTOR", SEED);
        add("actor_heroine", G2, "Best Heroine", "PEOPLE_SEED", "heroine", "ACTOR", SEED);
        add("actor_villain", G2, "Best Villain", "PEOPLE_SEED", "villain", "ACTOR", SEED);
        add("actor_comedian", G2, "Best Comedian", "PEOPLE_SEED", "comedian", "ACTOR", SEED);
        add("actor_supporting", G2, "Best Supporting Actor", "PEOPLE_SEED", "supporting_actor", "ACTOR", SEED);
        add("actress_supporting", G2, "Best Supporting Actress", "PEOPLE_SEED", "supporting_actress", "ACTOR", SEED);
        add("actor_debut", G2, "Best Debut Actor", "PEOPLE_SEED", "debut_actor", "ACTOR", SEED);
        add("actress_debut", G2, "Best Debut Actress", "PEOPLE_SEED", "debut_actress", "ACTOR", SEED);
        add("actor_dancer", G2, "Best Dancer", "PEOPLE_SEED", "dancer", "ACTOR", SEED);
        add("actor_action", G2, "Best Action Hero", "PEOPLE_SEED", "action_hero", "ACTOR", SEED);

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

        String G5 = "4. Technical";
        add("tech_director", G5, "Best Director", "DIRECTOR", "director", "DIRECTOR", "Starter list plus directors from your database.");
        add("tech_cinematographer", G5, "Best Cinematographer", "PEOPLE_SEED", "cinematographer", "CREW", SEED);
        add("tech_editor", G5, "Best Editor", "PEOPLE_SEED", "editor", "CREW", SEED);
        add("tech_screenwriter", G5, "Best Screenwriter", "PEOPLE_SEED", "screenwriter", "CREW", SEED);
        add("tech_action_choreo", G5, "Best Action Choreographer", "PEOPLE_SEED", "action_choreographer", "CREW", SEED);
        add("tech_art", G5, "Best Art Director", "PEOPLE_SEED", "art_director", "CREW", SEED);
        add("tech_vfx", G5, "Best VFX", "PEOPLE_SEED", "vfx", "CREW", SEED);
        add("tech_costume", G5, "Best Costume Designer", "PEOPLE_SEED", "costume", "CREW", SEED);

        String G6 = "5. Special & Fun";
        add("fun_pair", G6, "Best On-Screen Pair", "PEOPLE_SEED", "pair", "PAIR", SEED);
        add("fun_father", G6, "Best Father Character", "PEOPLE_SEED", "father", "ACTOR", "Bid on the actors who played it best. " + SEED);
        add("fun_mother", G6, "Best Mother Character", "PEOPLE_SEED", "mother", "ACTOR", "Bid on the actors who played it best. " + SEED);
        add("fun_friend", G6, "Best Friend Character", "PEOPLE_SEED", "friend", "ACTOR", "Bid on the actors who played it best. " + SEED);
        add("fun_police", G6, "Best Police Character", "PEOPLE_SEED", "police", "ACTOR", "Bid on the actors who played it best. " + SEED);
        add("fun_villain_entry", G6, "Best Villain Entry", "PEOPLE_SEED", "villain", "ACTOR", "Bid on the villains with the best entries. " + SEED);
        add("fun_interval", G6, "Best Interval Block", "MOVIE_ALL", "", "MOVIE", SCENE);
        add("fun_climax", G6, "Best Climax", "MOVIE_ALL", "", "MOVIE", SCENE);
        add("fun_twist", G6, "Best Twist", "MOVIE_ALL", "", "MOVIE", SCENE);
        add("fun_intro", G6, "Best Intro Scene", "MOVIE_ALL", "", "MOVIE", SCENE);

        String G7 = "6. Challenge";
        add("ch_100cr", G7, "100 Crore Movie", "MOVIE_METRIC", "HUNDRED_CR", "MOVIE", "Revenue about 12 million USD or more (about 100 crore rupees). " + RULE);
        add("ch_highest", G7, "Highest Collection Movie", "MOVIE_METRIC", "HIGHEST_COLLECTION", "MOVIE", "Highest revenue first.");
        add("ch_one_hit", G7, "One-Hit Wonder Actor", "ACTOR_ONE_HIT", "", "ACTOR", "Actors with only one film in your database.");
        add("ch_debut_movie", G7, "Best Debut Movie", "MOVIE_METRIC", "DEBUT", "MOVIE", "Movies by directors with only one film in your database.");
        add("ch_remake", G7, "Best Remake Movie", "MOVIE_METRIC", "REMAKE", "MOVIE", "Approximate: looks for the word remake in the description.");
        add("ch_sequel", G7, "Best Sequel", "MOVIE_METRIC", "SEQUEL", "MOVIE", "Approximate: looks for part numbers in the title.");
        add("ch_franchise", G7, "Best Franchise", "MOVIE_METRIC", "SEQUEL", "MOVIE", "Approximate: looks for part numbers in the title.");
        add("ch_flop_good", G7, "Best Flop but Good Movie", "MOVIE_METRIC", "FLOP_GOOD", "MOVIE", "Good ratings but revenue below budget.");
        add("ch_underrated", G7, "Best Underrated Movie", "MOVIE_METRIC", "UNDERRATED", "MOVIE", "Good ratings, fewer votes.");
        add("ch_multistarrer", G7, "Best Multi-Starrer", "MOVIE_METRIC", "MULTISTAR", "MOVIE", "Movies with 3 or more stars in your database.");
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
