package io.github.thekaveman12.moodist.data

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import io.github.thekaveman12.moodist.R

@Immutable
data class Sound(
    val id: String,
    val label: String,
    /** Path inside the APK's assets. */
    val asset: String,
    @param:DrawableRes val icon: Int,
)

@Immutable
data class SoundCategory(
    val id: String,
    val title: String,
    @param:DrawableRes val icon: Int,
    val sounds: List<Sound>,
)

/** The sound library, in the same order as the web app. */
object SoundCatalog {
    val categories: List<SoundCategory> = listOf(
        SoundCategory(
            "nature", "Nature", R.drawable.ic_tree,
            listOf(
                Sound("river", "River", "sounds/nature/river.opus", R.drawable.ic_river),
                Sound("waves", "Waves", "sounds/nature/waves.opus", R.drawable.ic_waves),
                Sound("campfire", "Campfire", "sounds/nature/campfire.opus", R.drawable.ic_fire),
                Sound("wind", "Wind", "sounds/nature/wind.opus", R.drawable.ic_wind),
                Sound("howling-wind", "Howling Wind", "sounds/nature/howling-wind.opus", R.drawable.ic_wind),
                Sound("wind-in-trees", "Wind in Trees", "sounds/nature/wind-in-trees.opus", R.drawable.ic_tree),
                Sound("waterfall", "Waterfall", "sounds/nature/waterfall.opus", R.drawable.ic_waterfall),
                Sound("walk-in-snow", "Walk in Snow", "sounds/nature/walk-in-snow.opus", R.drawable.ic_snowflake),
                Sound("walk-on-leaves", "Walk on Leaves", "sounds/nature/walk-on-leaves.opus", R.drawable.ic_leaf),
                Sound("walk-on-gravel", "Walk on Gravel", "sounds/nature/walk-on-gravel.opus", R.drawable.ic_stones),
                Sound("droplets", "Droplets", "sounds/nature/droplets.opus", R.drawable.ic_droplet),
                Sound("jungle", "Jungle", "sounds/nature/jungle.opus", R.drawable.ic_jungle),
            ),
        ),
        SoundCategory(
            "rain", "Rain", R.drawable.ic_rain,
            listOf(
                Sound("light-rain", "Light Rain", "sounds/rain/light-rain.opus", R.drawable.ic_rain),
                Sound("heavy-rain", "Heavy Rain", "sounds/rain/heavy-rain.opus", R.drawable.ic_rain_heavy),
                Sound("thunder", "Thunder", "sounds/rain/thunder.opus", R.drawable.ic_thunder),
                Sound("rain-on-window", "Rain on Window", "sounds/rain/rain-on-window.opus", R.drawable.ic_window),
                Sound("rain-on-car-roof", "Rain on Car Roof", "sounds/rain/rain-on-car-roof.opus", R.drawable.ic_car),
                Sound("rain-on-umbrella", "Rain on Umbrella", "sounds/rain/rain-on-umbrella.opus", R.drawable.ic_umbrella),
                Sound("rain-on-tent", "Rain on Tent", "sounds/rain/rain-on-tent.opus", R.drawable.ic_tent),
                Sound("rain-on-leaves", "Rain on Leaves", "sounds/rain/rain-on-leaves.opus", R.drawable.ic_leaf),
            ),
        ),
        SoundCategory(
            "animals", "Animals", R.drawable.ic_dog,
            listOf(
                Sound("birds", "Birds", "sounds/animals/birds.opus", R.drawable.ic_bird),
                Sound("seagulls", "Seagulls", "sounds/animals/seagulls.opus", R.drawable.ic_seagull),
                Sound("crickets", "Crickets", "sounds/animals/crickets.opus", R.drawable.ic_cricket),
                Sound("wolf", "Wolf", "sounds/animals/wolf.opus", R.drawable.ic_wolf),
                Sound("owl", "Owl", "sounds/animals/owl.opus", R.drawable.ic_owl),
                Sound("frog", "Frog", "sounds/animals/frog.opus", R.drawable.ic_frog),
                Sound("dog-barking", "Dog Barking", "sounds/animals/dog-barking.opus", R.drawable.ic_dog_bark),
                Sound("horse-gallop", "Horse Gallop", "sounds/animals/horse-gallop.opus", R.drawable.ic_horse),
                Sound("cat-purring", "Cat Purring", "sounds/animals/cat-purring.opus", R.drawable.ic_cat),
                Sound("crows", "Crows", "sounds/animals/crows.opus", R.drawable.ic_crow),
                Sound("whale", "Whale", "sounds/animals/whale.opus", R.drawable.ic_whale),
                Sound("beehive", "Beehive", "sounds/animals/beehive.opus", R.drawable.ic_beehive),
                Sound("woodpecker", "Woodpecker", "sounds/animals/woodpecker.opus", R.drawable.ic_woodpecker),
                Sound("chickens", "Chickens", "sounds/animals/chickens.opus", R.drawable.ic_chicken),
                Sound("cows", "Cows", "sounds/animals/cows.opus", R.drawable.ic_cow),
                Sound("sheep", "Sheep", "sounds/animals/sheep.opus", R.drawable.ic_sheep),
            ),
        ),
        SoundCategory(
            "urban", "Urban", R.drawable.ic_city,
            listOf(
                Sound("highway", "Highway", "sounds/urban/highway.opus", R.drawable.ic_highway),
                Sound("road", "Road", "sounds/urban/road.opus", R.drawable.ic_road),
                Sound("ambulance-siren", "Ambulance Siren", "sounds/urban/ambulance-siren.opus", R.drawable.ic_siren),
                Sound("busy-street", "Busy Street", "sounds/urban/busy-street.opus", R.drawable.ic_soundwave),
                Sound("crowd", "Crowd", "sounds/urban/crowd.opus", R.drawable.ic_people),
                Sound("traffic", "Traffic", "sounds/urban/traffic.opus", R.drawable.ic_traffic),
                Sound("fireworks", "Fireworks", "sounds/urban/fireworks.opus", R.drawable.ic_sparkle),
            ),
        ),
        SoundCategory(
            "places", "Places", R.drawable.ic_pin,
            listOf(
                Sound("cafe", "Cafe", "sounds/places/cafe.opus", R.drawable.ic_coffee),
                Sound("airport", "Airport", "sounds/places/airport.opus", R.drawable.ic_plane),
                Sound("church", "Church", "sounds/places/church.opus", R.drawable.ic_church),
                Sound("temple", "Temple", "sounds/places/temple.opus", R.drawable.ic_temple),
                Sound("construction-site", "Construction Site", "sounds/places/construction-site.opus", R.drawable.ic_construction),
                Sound("underwater", "Underwater", "sounds/places/underwater.opus", R.drawable.ic_scuba),
                Sound("crowded-bar", "Crowded Bar", "sounds/places/crowded-bar.opus", R.drawable.ic_beer),
                Sound("night-village", "Night Village", "sounds/places/night-village.opus", R.drawable.ic_village),
                Sound("subway-station", "Subway Station", "sounds/places/subway-station.opus", R.drawable.ic_subway),
                Sound("office", "Office", "sounds/places/office.opus", R.drawable.ic_office),
                Sound("supermarket", "Supermarket", "sounds/places/supermarket.opus", R.drawable.ic_basket),
                Sound("carousel", "Carousel", "sounds/places/carousel.opus", R.drawable.ic_carousel),
                Sound("laboratory", "Laboratory", "sounds/places/laboratory.opus", R.drawable.ic_experiment),
                Sound("laundry-room", "Laundry Room", "sounds/places/laundry-room.opus", R.drawable.ic_dryer),
                Sound("restaurant", "Restaurant", "sounds/places/restaurant.opus", R.drawable.ic_restaurant),
                Sound("library", "Library", "sounds/places/library.opus", R.drawable.ic_book),
            ),
        ),
        SoundCategory(
            "transport", "Transport", R.drawable.ic_car,
            listOf(
                Sound("train", "Train", "sounds/transport/train.opus", R.drawable.ic_train),
                Sound("inside-a-train", "Inside a Train", "sounds/transport/inside-a-train.opus", R.drawable.ic_train),
                Sound("airplane", "Airplane", "sounds/transport/airplane.opus", R.drawable.ic_plane),
                Sound("submarine", "Submarine", "sounds/transport/submarine.opus", R.drawable.ic_submarine),
                Sound("sailboat", "Sailboat", "sounds/transport/sailboat.opus", R.drawable.ic_sailboat),
                Sound("rowing-boat", "Rowing Boat", "sounds/transport/rowing-boat.opus", R.drawable.ic_rowboat),
            ),
        ),
        SoundCategory(
            "things", "Things", R.drawable.ic_toy,
            listOf(
                Sound("keyboard", "Keyboard", "sounds/things/keyboard.opus", R.drawable.ic_keyboard),
                Sound("typewriter", "Typewriter", "sounds/things/typewriter.opus", R.drawable.ic_typewriter),
                Sound("paper", "Paper", "sounds/things/paper.opus", R.drawable.ic_paper),
                Sound("clock", "Clock", "sounds/things/clock.mp3", R.drawable.ic_clock),
                Sound("wind-chimes", "Wind Chimes", "sounds/things/wind-chimes.opus", R.drawable.ic_chimes),
                Sound("singing-bowl", "Singing Bowl", "sounds/things/singing-bowl.opus", R.drawable.ic_bowl),
                Sound("ceiling-fan", "Ceiling Fan", "sounds/things/ceiling-fan.opus", R.drawable.ic_fan),
                Sound("dryer", "Dryer", "sounds/things/dryer.mp3", R.drawable.ic_dryer),
                Sound("slide-projector", "Slide Projector", "sounds/things/slide-projector.opus", R.drawable.ic_projector),
                Sound("boiling-water", "Boiling Water", "sounds/things/boiling-water.opus", R.drawable.ic_water_drop),
                Sound("bubbles", "Bubbles", "sounds/things/bubbles.opus", R.drawable.ic_bubbles),
                Sound("tuning-radio", "Tuning Radio", "sounds/things/tuning-radio.opus", R.drawable.ic_radio),
                Sound("morse-code", "Morse Code", "sounds/things/morse-code.mp3", R.drawable.ic_morse),
                Sound("washing-machine", "Washing Machine", "sounds/things/washing-machine.opus", R.drawable.ic_washing_machine),
                Sound("vinyl-effect", "Vinyl Effect", "sounds/things/vinyl-effect.opus", R.drawable.ic_vinyl),
                Sound("windshield-wipers", "Windshield Wipers", "sounds/things/windshield-wipers.opus", R.drawable.ic_wiper),
            ),
        ),
        SoundCategory(
            "noise", "Noise", R.drawable.ic_soundwave,
            listOf(
                Sound("white-noise", "White Noise", "sounds/noise/white-noise.wav", R.drawable.ic_noise),
                Sound("pink-noise", "Pink Noise", "sounds/noise/pink-noise.wav", R.drawable.ic_noise),
                Sound("brown-noise", "Brown Noise", "sounds/noise/brown-noise.wav", R.drawable.ic_noise),
            ),
        ),
    )

    val sounds: List<Sound> = categories.flatMap { it.sounds }
    val byId: Map<String, Sound> = sounds.associateBy { it.id }
}
