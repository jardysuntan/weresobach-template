package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * Lightweight trip list item used by the TripList screen and related flows.
 *
 * Mirrors the shape of rows returned by `get_my_trips` / `get_trip_by_join_code`
 * RPCs (see `supabase/migrations/001_multi_tenant.sql`).
 */
@Serializable
data class TripSummary(
    val id: String,              // UUID
    val name: String,
    val tagline: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val location: String = "",
    val joinCode: String = "",
    val organizerCode: String = "",
    val viewerCode: String = "",
    /** Auth-user id of the trip creator. Used by the client to gate
     *  destructive actions (Delete Trip) to the creator only. Nullable
     *  for trips created before auth landed. */
    val userId: String? = null,
)
