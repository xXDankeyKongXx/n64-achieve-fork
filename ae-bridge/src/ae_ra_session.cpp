#include "ae_ra_session.h"

#include <cstdio>

static std::string escape(const char* s) {
    std::string out;
    if (!s) return out;
    for (; *s; ++s) {
        const unsigned char c = (unsigned char)*s;
        if (c == '"') out += "\\\"";
        else if (c == '\\') out += "\\\\";
        else if (c < 0x20) {
            char buf[8];
            snprintf(buf, sizeof(buf), "\\u%04x", c);
            out += buf;
        }
        else out += *s;
    }
    return out;
}

static rc_client_achievement_list_t* create_list(rc_client_t* client) {
    if (!client || !rc_client_is_game_loaded(client)) return nullptr;
    return rc_client_create_achievement_list(client,
        RC_CLIENT_ACHIEVEMENT_CATEGORY_CORE_AND_UNOFFICIAL,
        RC_CLIENT_ACHIEVEMENT_LIST_GROUPING_LOCK_STATE);
}

std::string ra_achievements_json(rc_client_t* client) {
    rc_client_achievement_list_t* list = create_list(client);
    if (!list) return "[]";

    // Only the primary set is listed, to match the counts shown when the game loads
    const uint32_t primary_id = list->num_buckets > 0 ? list->buckets[0].subset_id : 0;
    std::string json = "[";
    for (uint32_t b = 0; b < list->num_buckets; b++) {
        const rc_client_achievement_bucket_t* bucket = &list->buckets[b];
        if (bucket->subset_id != primary_id) continue;
        for (uint32_t a = 0; a < bucket->num_achievements; a++) {
            const rc_client_achievement_t* ach = bucket->achievements[a];
            if (ach->id >= RA_WARNING_ID) continue;
            const bool unlocked = ach->state == RC_CLIENT_ACHIEVEMENT_STATE_UNLOCKED;
            if (json.size() > 1) json += ',';
            json += "{\"t\":\"" + escape(ach->title) + "\""
                + ",\"d\":\"" + escape(ach->description) + "\""
                + ",\"p\":" + std::to_string(ach->points)
                + ",\"b\":\"" + escape(unlocked ? ach->badge_url : ach->badge_locked_url) + "\""
                + ",\"u\":" + (unlocked ? "1" : "0") + "}";
        }
    }
    rc_client_destroy_achievement_list(list);
    return json + "]";
}

std::string ra_emulator_warning(rc_client_t* client) {
    std::string warning;
    rc_client_achievement_list_t* list = create_list(client);
    if (!list) return warning;
    for (uint32_t b = 0; b < list->num_buckets && warning.empty(); b++) {
        for (uint32_t a = 0; a < list->buckets[b].num_achievements; a++) {
            const rc_client_achievement_t* ach = list->buckets[b].achievements[a];
            if (ach->id >= RA_WARNING_ID && ach->title) {
                warning = ach->title;
                break;
            }
        }
    }
    rc_client_destroy_achievement_list(list);
    return warning;
}

void RaResetDelay::processFrame(rc_client_t* client) {
    if (mFramesLeft > 0) {
        if (--mFramesLeft > 0) {
            rc_client_idle(client);
            return;
        }
        rc_client_reset(client);
    }
    rc_client_do_frame(client);
}
