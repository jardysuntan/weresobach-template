package com.weressobach.app.data

import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.TripMetadata
import com.weressobach.app.model.Attachment
import com.weressobach.app.model.Comment
import com.weressobach.app.model.Decision
import com.weressobach.app.model.DecisionStatus
import com.weressobach.app.model.Event
import com.weressobach.app.model.GolfRound
import com.weressobach.app.model.Housing
import com.weressobach.app.model.PollOption
import com.weressobach.app.model.PostType
import com.weressobach.app.model.RSVP
import com.weressobach.app.model.RSVPStatus
import com.weressobach.app.model.Reaction
import com.weressobach.app.model.Room
import com.weressobach.app.model.UpdatePost
import com.weressobach.app.model.User
import com.weressobach.app.model.Venue

object DemoData {

    // -- Golfers (Tue-Sun) --
    private val golfers = listOf(
        User(
            id = "yangzi", name = "Yangzi", nickname = "The Groom", role = "groom",
            instagram = "theyangziriver",
            arrivalDate = "2026-05-26", departureDate = "2026-05-31", isGolfer = true,
        ),
        User(
            id = "jared", name = "Jared", role = "Organizer",
            instagram = "jaredsuntan",
            arrivalDate = "2026-05-26", departureDate = "2026-05-31", isGolfer = true,
        ),
        User(
            id = "albert", name = "Albert", role = "Golf Lead",
            instagram = "albertweng13",
            arrivalDate = "2026-05-26", departureDate = "2026-05-31", isGolfer = true,
        ),
        User(
            id = "steven", name = "Steven", role = "Club + Dining",
            instagram = "stevenchen313",
            arrivalDate = "2026-05-26", departureDate = "2026-05-31", isGolfer = true,
        ),
        User(
            id = "daniel", name = "Daniel", role = "Housing",
            instagram = "heisdaniel",
            arrivalDate = "2026-05-26", departureDate = "2026-05-31", isGolfer = true,
        ),
    )

    // -- Non-golf (Fri-Sun) --
    private val nonGolfers = listOf(
        User(id = "sean", name = "Sean", instagram = "seanl", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "jimmy", name = "Jimmy", instagram = "jimmyc", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "gabe", name = "Gabe", instagram = "gabem", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "alex", name = "Alex", instagram = "alexr", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "jake", name = "Jake", instagram = "jakep", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "julian", name = "Julian", instagram = "julians", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "yc", name = "YC", instagram = "ychuang", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "lenny", name = "Lenny", instagram = "lennyk", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "jtau", name = "JTau", instagram = "jtau", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
        User(id = "philip", name = "Philip", instagram = "philipw", arrivalDate = "2026-05-29", departureDate = "2026-05-31"),
    )

    private val guests = golfers + nonGolfers
    private val golferIds = golfers.map { it.id }

    private val venues = listOf(
        Venue(
            id = "cosmo",
            name = "The Cosmopolitan",
            address = "3708 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1098, longitude = -115.1728,
            type = "hotel",
            url = "https://www.cosmopolitanlasvegas.com",
            selected = true,
        ),
        Venue(
            id = "shadow_creek",
            name = "Shadow Creek Golf Course",
            address = "3 Shadow Creek Dr, North Las Vegas, NV 89081",
            latitude = 36.2583, longitude = -115.1536,
            type = "golf_course",
            selected = true,
        ),
        Venue(
            id = "tpc_vegas",
            name = "TPC Las Vegas",
            address = "9851 Canyon Run Dr, Las Vegas, NV 89144",
            latitude = 36.1942, longitude = -115.3178,
            type = "golf_course",
            selected = true,
        ),
        Venue(
            id = "wynn_golf",
            name = "Wynn Golf Club",
            address = "3131 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1291, longitude = -115.1664,
            type = "golf_course",
            selected = true,
        ),
        Venue(
            id = "stk",
            name = "STK Las Vegas",
            address = "3708 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1098, longitude = -115.1728,
            type = "restaurant",
            shortlisted = true,
        ),
        Venue(
            id = "hakkasan",
            name = "Hakkasan",
            address = "3799 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1023, longitude = -115.1703,
            type = "restaurant",
            selected = true,
        ),
        Venue(
            id = "hells_kitchen",
            name = "Hell's Kitchen",
            address = "3570 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1162, longitude = -115.1745,
            type = "restaurant",
            selected = true,
        ),
        Venue(
            id = "marquee",
            name = "Marquee Dayclub",
            address = "3708 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1098, longitude = -115.1728,
            type = "dayclub",
            selected = true,
        ),
        Venue(
            id = "xs",
            name = "XS Nightclub",
            address = "3131 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1291, longitude = -115.1664,
            type = "nightclub",
            selected = true,
        ),
        Venue(
            id = "catch",
            name = "Catch Las Vegas",
            address = "3730 Las Vegas Blvd S, Las Vegas, NV 89158",
            latitude = 36.1093, longitude = -115.1744,
            type = "restaurant",
            selected = true,
        ),
        Venue(
            id = "nobu",
            name = "Nobu Las Vegas",
            address = "3570 Las Vegas Blvd S, Las Vegas, NV 89109",
            latitude = 36.1162, longitude = -115.1745,
            type = "restaurant",
            shortlisted = true,
        ),
        Venue(
            id = "carbone",
            name = "Carbone",
            address = "3730 Las Vegas Blvd S, Las Vegas, NV 89158",
            latitude = 36.1093, longitude = -115.1744,
            type = "restaurant",
            shortlisted = true,
        ),
    )

    private val events = listOf(
        // Tue May 26 -- Arrival
        Event(
            id = "arrival", title = "Arrival & Check-In",
            description = "Check into The Cosmopolitan. Penthouse suite.",
            date = "2026-05-26", startTime = "14:00", endTime = "16:00",
            venueId = "cosmo", type = "logistics", category = "Housing", locked = true,
        ),
        Event(
            id = "welcome_dinner", title = "Casual Dinner",
            description = "Steaks and first-night toasts at STK.",
            date = "2026-05-26", startTime = "19:30", endTime = "22:00",
            venueId = "stk", type = "dinner", category = "Food", outfit = "Smart casual",
        ),

        // Wed May 27 -- Golf 1 + Recovery + Dinner
        Event(
            id = "golf_shadow", title = "Golf -- Shadow Creek",
            description = "Scramble format. Limo pickup at hotel lobby.",
            date = "2026-05-27", startTime = "08:00", endTime = "13:00",
            venueId = "shadow_creek", type = "golf", category = "Golf",
            outfit = "Golf attire. Collared shirt required.", locked = true,
        ),
        Event(
            id = "pool_recovery_wed", title = "Pool Recovery",
            description = "Chill at the Cosmo pool. Hydrate.",
            date = "2026-05-27", startTime = "14:00", endTime = "17:00",
            venueId = "cosmo", type = "activity", category = "TBD",
        ),
        Event(
            id = "dinner_hakkasan", title = "Dinner at Hakkasan",
            description = "Cantonese cuisine. Private dining room.",
            date = "2026-05-27", startTime = "19:00", endTime = "21:30",
            venueId = "hakkasan", type = "dinner", category = "Food", outfit = "Business casual",
        ),

        // Thu May 28 -- Golf 2 + Pool + Dinner
        Event(
            id = "golf_tpc", title = "Golf -- TPC Las Vegas",
            description = "Best ball format. Early tee time.",
            date = "2026-05-28", startTime = "07:30", endTime = "12:30",
            venueId = "tpc_vegas", type = "golf", category = "Golf",
            outfit = "Golf attire", locked = true,
        ),
        Event(
            id = "pool_thu", title = "Pool Afternoon",
            description = "Cabana reserved. Poolside service.",
            date = "2026-05-28", startTime = "13:30", endTime = "17:00",
            venueId = "cosmo", type = "activity", category = "TBD",
        ),
        Event(
            id = "dinner_hells", title = "Dinner at Hell's Kitchen",
            description = "Gordon Ramsay's. Beef Wellington is mandatory.",
            date = "2026-05-28", startTime = "19:00", endTime = "21:30",
            venueId = "hells_kitchen", type = "dinner", category = "Food", outfit = "Smart casual",
        ),

        // Fri May 29 -- Golf 3 + Welcome Dinner
        Event(
            id = "golf_wynn", title = "Golf -- Wynn Golf Club",
            description = "Skins match. The final round.",
            date = "2026-05-29", startTime = "08:00", endTime = "13:00",
            venueId = "wynn_golf", type = "golf", category = "Golf",
            outfit = "Golf attire. Collared shirt required.", locked = true,
        ),
        Event(
            id = "free_afternoon_fri", title = "Free Afternoon",
            description = "Spa, pool, or explore the strip.",
            date = "2026-05-29", startTime = "14:00", endTime = "18:00",
            venueId = "cosmo", type = "free", category = "TBD",
        ),
        Event(
            id = "welcome_dinner_fri", title = "Welcome Dinner",
            description = "The main welcome dinner. Toasts and speeches.",
            date = "2026-05-29", startTime = "19:30", endTime = "22:00",
            venueId = "catch", type = "dinner", category = "Food",
            outfit = "Dress to impress", anchor = true, locked = true,
        ),

        // Sat May 30 -- Brunch + Dayclub + Final Dinner + Club Night
        Event(
            id = "brunch_sat", title = "Brunch",
            description = "Late brunch before the big day.",
            date = "2026-05-30", startTime = "11:00", endTime = "12:30",
            venueId = "cosmo", type = "meal", category = "Food",
        ),
        Event(
            id = "dayclub", title = "Marquee Dayclub",
            description = "Cabana reserved. The main party.",
            date = "2026-05-30", startTime = "13:00", endTime = "18:00",
            venueId = "marquee", type = "activity", category = "Dayclub",
            anchor = true, locked = true,
        ),
        Event(
            id = "final_dinner", title = "Final Dinner",
            description = "Last supper. Location TBD by crew vote.",
            date = "2026-05-30", startTime = "20:00", endTime = "22:00",
            type = "dinner", category = "Food", outfit = "All black",
        ),
        Event(
            id = "club_night", title = "XS Nightclub",
            description = "VIP table. The grand finale.",
            date = "2026-05-30", startTime = "22:30", endTime = "03:00",
            venueId = "xs", type = "activity", category = "Club",
            outfit = "All black. No sneakers.", anchor = true, locked = true,
        ),

        // Sun May 31 -- Recovery + Departures
        Event(
            id = "recovery_brunch", title = "Recovery Brunch",
            description = "Hair of the dog. Farewell meal.",
            date = "2026-05-31", startTime = "10:00", endTime = "11:30",
            venueId = "cosmo", type = "meal", category = "Food",
        ),
        Event(
            id = "checkout", title = "Checkout & Departures",
            description = "Check out by noon. Safe travels.",
            date = "2026-05-31", startTime = "11:00", endTime = "14:00",
            venueId = "cosmo", type = "logistics", category = "Housing", locked = true,
        ),
    )

    private val defaultChecklist = listOf(
        "Golf balls", "Glove", "Sunscreen", "Water bottle", "Towel", "Hat / visor",
    )

    private val golfRounds = listOf(
        GolfRound(
            id = "round_shadow", venueId = "shadow_creek",
            date = "2026-05-27", teeTime = "08:00",
            playerIds = golferIds, format = "scramble",
            notes = "Limo pickup at hotel lobby at 7:00 AM. Shadow Creek provides complimentary limo service.",
            dressCode = "Collared shirt required. No denim. Soft spikes only.",
            pairings = listOf(
                listOf("yangzi", "jared", "albert"),
                listOf("steven", "daniel"),
            ),
            checklist = defaultChecklist,
        ),
        GolfRound(
            id = "round_tpc", venueId = "tpc_vegas",
            date = "2026-05-28", teeTime = "07:30",
            playerIds = golferIds, format = "best_ball",
            notes = "Driving range opens at 6:30 AM. Carts included. Course is desert-links style.",
            dressCode = "Collared shirt. Golf shoes required.",
            pairings = listOf(
                listOf("yangzi", "steven", "daniel"),
                listOf("jared", "albert"),
            ),
            checklist = defaultChecklist,
        ),
        GolfRound(
            id = "round_wynn", venueId = "wynn_golf",
            date = "2026-05-29", teeTime = "08:00",
            playerIds = golferIds, format = "skins",
            notes = "The final round. Skins match -- bring cash for side bets. Walking distance from hotel.",
            dressCode = "Collared shirt required. No cargo shorts.",
            pairings = listOf(
                listOf("yangzi", "albert", "steven"),
                listOf("jared", "daniel"),
            ),
            checklist = defaultChecklist,
        ),
    )

    private val decisions = listOf(
        Decision(
            id = "farewell_spot",
            question = "Final dinner spot?",
            options = listOf("Catch", "Nobu", "Carbone"),
            deadline = "2026-05-28",
            status = DecisionStatus.SHORTLIST,
            ownerId = "steven",
            notes = "Catch is where the welcome dinner is -- might want variety. Nobu and Carbone are both top tier.",
        ),
        Decision(
            id = "day3_activity",
            question = "Thursday afternoon activity?",
            options = listOf("TopGolf", "Shooting range", "ATV desert tour"),
            deadline = "2026-05-26",
            status = DecisionStatus.OPEN,
            ownerId = "jared",
        ),
        Decision(
            id = "club_night_dress",
            question = "Saturday night dress code?",
            options = listOf("All black", "Smart casual", "Theme: white party"),
            status = DecisionStatus.LOCKED,
            ownerId = "steven",
            finalSelection = "All black",
            notes = "Locked in. All black for XS. No sneakers.",
        ),
    )

    private val updates = listOf(
        // Pinned welcome post
        UpdatePost(
            id = "welcome", authorId = "jared",
            title = "YangziHeSoBach is officially on",
            body = "The squad is locked in. Vegas, May 26-31. Golf-first, party weekend. Let's go.",
            timestamp = "2026-04-15T10:00:00Z", pinned = true,
            reactions = listOf(
                Reaction(type = "fire", userIds = listOf("yangzi", "albert", "steven", "daniel", "sean", "jimmy")),
                Reaction(type = "party", userIds = listOf("gabe", "alex", "jake", "julian")),
            ),
            comments = listOf(
                Comment(id = "c1", authorId = "yangzi", body = "LET'S RIDE", timestamp = "2026-04-15T10:05:00Z"),
                Comment(id = "c2", authorId = "albert", body = "Golf bags are packed", timestamp = "2026-04-15T10:12:00Z"),
                Comment(id = "c3", authorId = "sean", body = "Counting down the days", timestamp = "2026-04-15T11:30:00Z"),
            ),
        ),

        // Hotel confirmed
        UpdatePost(
            id = "hotel_confirmed", authorId = "daniel",
            title = "Hotel confirmed",
            body = "Cosmopolitan penthouse suite booked. Two bedrooms, wraparound terrace, strip views.",
            timestamp = "2026-04-20T14:30:00Z",
            type = PostType.BULLET,
            bulletItems = listOf(
                "Wraparound terrace with strip views",
                "Two king bedrooms + living area",
                "Pool & cabana access included",
                "Valet parking arranged",
            ),
            reactions = listOf(
                Reaction(type = "fire", userIds = listOf("yangzi", "jared", "steven")),
            ),
            comments = listOf(
                Comment(id = "c4", authorId = "steven", body = "The terrace is going to be insane", timestamp = "2026-04-20T15:00:00Z"),
            ),
        ),

        // Golf booked
        UpdatePost(
            id = "golf_booked", authorId = "albert",
            title = "Golf is booked",
            body = "Three rounds locked in. Bring your A game.",
            timestamp = "2026-05-01T09:00:00Z",
            type = PostType.BULLET,
            bulletItems = listOf(
                "Wed: Shadow Creek -- scramble format",
                "Thu: TPC Las Vegas -- best ball",
                "Fri: Wynn Golf Club -- skins match",
            ),
            reactions = listOf(
                Reaction(type = "golf", userIds = listOf("yangzi", "jared", "steven", "daniel")),
                Reaction(type = "fire", userIds = listOf("albert")),
            ),
        ),

        // Dinner poll
        UpdatePost(
            id = "dinner_poll", authorId = "steven",
            title = "Vote: Saturday final dinner",
            body = "Three options on the shortlist. Cast your vote.",
            timestamp = "2026-05-05T16:00:00Z",
            type = PostType.POLL,
            pollOptions = listOf(
                PollOption(id = "poll_catch", label = "Catch", voterIds = listOf("jared", "albert", "sean")),
                PollOption(id = "poll_nobu", label = "Nobu", voterIds = listOf("yangzi", "steven", "daniel", "jimmy", "gabe")),
                PollOption(id = "poll_carbone", label = "Carbone", voterIds = listOf("alex", "jake", "julian")),
            ),
            reactions = listOf(
                Reaction(type = "beer", userIds = listOf("yangzi", "steven")),
            ),
        ),

        // Packing list
        UpdatePost(
            id = "packing_list", authorId = "jared",
            title = "Packing essentials",
            body = "Don't forget these. Vegas in late May is 90+ degrees.",
            timestamp = "2026-05-10T11:00:00Z",
            type = PostType.BULLET,
            bulletItems = listOf(
                "Sunscreen (SPF 50+)",
                "Golf attire -- collared shirts, no denim",
                "All-black outfit for Saturday night",
                "Comfortable walking shoes for the strip",
                "Swimsuit + coverup for dayclub",
                "Chargers / portable battery",
            ),
            reactions = listOf(
                Reaction(type = "fire", userIds = listOf("daniel")),
            ),
            comments = listOf(
                Comment(id = "c5", authorId = "gabe", body = "Do we need golf shoes or do they rent?", timestamp = "2026-05-10T12:00:00Z"),
                Comment(id = "c6", authorId = "albert", body = "Bring your own if you have them. Rentals available at all 3 courses.", timestamp = "2026-05-10T12:15:00Z"),
            ),
        ),

        // Activity poll
        UpdatePost(
            id = "activity_poll", authorId = "jared",
            title = "Vote: Thursday afternoon",
            body = "We have a free afternoon on Thursday. What do we want to do?",
            timestamp = "2026-05-12T09:00:00Z",
            type = PostType.POLL,
            pollOptions = listOf(
                PollOption(id = "poll_topgolf", label = "TopGolf", voterIds = listOf("albert", "steven", "daniel")),
                PollOption(id = "poll_shooting", label = "Shooting range", voterIds = listOf("yangzi", "jared", "sean", "jimmy")),
                PollOption(id = "poll_atv", label = "ATV desert tour", voterIds = listOf("gabe", "alex")),
            ),
        ),

        // XS nightclub details
        UpdatePost(
            id = "xs_details", authorId = "steven",
            title = "XS Nightclub -- Saturday",
            body = "VIP table confirmed for 15. Dress code is all black, no sneakers. Doors at 10:30 PM.",
            timestamp = "2026-05-15T18:00:00Z",
            attachments = listOf(
                Attachment(id = "att1", label = "XS Dress Code", url = "https://xslasvegas.com/dress-code"),
            ),
            reactions = listOf(
                Reaction(type = "party", userIds = listOf("yangzi", "jared", "albert", "steven", "daniel", "sean", "jimmy", "gabe")),
                Reaction(type = "fire", userIds = listOf("alex", "jake", "julian")),
            ),
            comments = listOf(
                Comment(id = "c7", authorId = "julian", body = "This is going to be legendary", timestamp = "2026-05-15T18:30:00Z"),
                Comment(id = "c8", authorId = "jimmy", body = "Can we get bottle service?", timestamp = "2026-05-15T19:00:00Z"),
                Comment(id = "c9", authorId = "steven", body = "Already included with the table", timestamp = "2026-05-15T19:05:00Z"),
            ),
        ),
    )

    private val housings = listOf(
        Housing(
            id = "cosmo_suite",
            venueId = "cosmo",
            type = "hotel",
            checkIn = "2026-05-26",
            checkOut = "2026-05-31",
            confirmationNumber = "COSMO-8472619",
            notes = "Penthouse suite on the 50th floor. Wraparound terrace with strip views. Contact Daniel for key pickup.",
            amenities = listOf(
                "Pool access",
                "Cabana reserved",
                "Valet parking",
                "Fitness center",
                "Wraparound terrace",
                "Strip views",
                "Room service",
                "Concierge",
                "Spa access",
                "In-room bar",
            ),
            rooms = listOf(
                Room(
                    id = "room_master",
                    name = "Master Bedroom",
                    bedType = "King",
                    guestIds = listOf("yangzi", "jared"),
                    notes = "Groom gets first pick",
                ),
                Room(
                    id = "room_second",
                    name = "Second Bedroom",
                    bedType = "King",
                    guestIds = listOf("albert", "steven"),
                ),
                Room(
                    id = "room_living",
                    name = "Living Area",
                    bedType = "2 Sofa beds",
                    guestIds = listOf("daniel", "sean", "jimmy"),
                    notes = "Sofa beds pull out. Extra pillows in closet.",
                ),
                Room(
                    id = "room_overflow",
                    name = "Adjoining Room",
                    bedType = "2 Queens",
                    guestIds = listOf("gabe", "alex", "jake", "julian"),
                    notes = "Connected via hallway door. Same floor.",
                ),
                Room(
                    id = "room_overflow_2",
                    name = "Adjoining Room 2",
                    bedType = "2 Queens",
                    guestIds = listOf("yc", "lenny", "jtau", "philip"),
                    notes = "Down the hall. Same floor.",
                ),
            ),
        ),
    )

    private val rsvps = guests.flatMap { guest: User ->
        events.mapNotNull { event: Event ->
            val arrival = guest.arrivalDate ?: return@mapNotNull null
            // Skip events before guest arrives
            if (event.date < arrival) return@mapNotNull null
            // Non-golfers skip golf events
            if (!guest.isGolfer && event.type == "golf") return@mapNotNull null
            RSVP(userId = guest.id, eventId = event.id, status = RSVPStatus.GOING)
        }
    }

    val config = AppConfig(
        version = 1,
        lastUpdated = "2026-05-15T18:00:00Z",
        guests = guests,
        events = events,
        venues = venues,
        decisions = decisions,
        golfRounds = golfRounds,
        housings = housings,
        updates = updates,
        rsvps = rsvps,
        joinCode = "YANGZI26",
        organizerCode = "BACH2026",
        tripMeta = TripMetadata(
            name = "Yangzi He's so Bach",
            tagline = "Golf-first. Party weekend.",
            startDate = "2026-05-26",
            endDate = "2026-05-31",
            location = "Las Vegas, late May",
            weatherSummary = "Dry and sunny. Pack sunscreen.",
            weatherTemp = "90-95 F",
        ),
    )
}
