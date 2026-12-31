#include "achievements.h"

#include <mutex>
#include <vector>
#include <rc_runtime.h>

static const uint32_t RAM_SIZE = 0x800000;

static std::mutex lock;
static bool running = false;
static bool stateLoaded = false;
static rc_runtime_t runtime;
static AchievementUnlocked onUnlocked = nullptr;
static std::vector<int> unlockedNow;

static uint32_t peek(uint32_t address, uint32_t bytes, void* ram)
{
	uint32_t value = 0;
	for (uint32_t i = 0; i < bytes && address + i < RAM_SIZE; i++)
		value |= (uint32_t) ((const uint8_t*) ram)[address + i] << (8 * i);
	return value;
}

static void onEvent(const rc_runtime_event_t* event)
{
	if (event->type == RC_RUNTIME_EVENT_ACHIEVEMENT_TRIGGERED) unlockedNow.push_back((int) event->id);
}

static void stop()
{
	if (running) rc_runtime_destroy(&runtime);
	running = false;
}

extern "C" __attribute__((visibility("default"))) void achievementsStart(AchievementUnlocked unlocked)
{
	std::lock_guard<std::mutex> guard(lock);
	stop();
	rc_runtime_init(&runtime);
	onUnlocked = unlocked;
	stateLoaded = true; // The first picture is only a starting point too
	running = true;
}

extern "C" __attribute__((visibility("default"))) int achievementsAdd(int id, const char* rule)
{
	std::lock_guard<std::mutex> guard(lock);
	return running ? rc_runtime_activate_achievement(&runtime, (uint32_t) id, rule, nullptr, 0) : -1;
}

extern "C" __attribute__((visibility("default"))) void achievementsStateLoaded()
{
	std::lock_guard<std::mutex> guard(lock);
	stateLoaded = true;
}

extern "C" __attribute__((visibility("default"))) void achievementsStop()
{
	std::lock_guard<std::mutex> guard(lock);
	stop();
}

void achievementsFrame(const uint8_t* ram)
{
	std::lock_guard<std::mutex> guard(lock);
	if (!running || ram == nullptr) return;

	unlockedNow.clear();
	rc_runtime_do_frame(&runtime, onEvent, peek, (void*) ram, nullptr);
	if (stateLoaded) {
		// That compared the memory from before and after loading. Start over from here.
		stateLoaded = false;
		rc_runtime_reset(&runtime);
		return;
	}
	for (int id : unlockedNow) {
		rc_runtime_deactivate_achievement(&runtime, (uint32_t) id);
		if (onUnlocked != nullptr) onUnlocked(id);
	}
}
