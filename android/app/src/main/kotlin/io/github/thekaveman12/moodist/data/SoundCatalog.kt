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
                Sound("river", "River", "sounds/nature/river.mp3", R.drawable.ic_river),
                Sound("waves", "Waves", "sounds/nature/waves.mp3", R.drawable.ic_waves),
                Sound("campfire", "Campfire", "sounds/nature/campfire.mp3", R.drawable.ic_fire),
                Sound("wind", "Wind", "sounds/nature/wind.mp3", R.drawable.ic_wind),
                Sound("howling-wind", "Howling Wind", "sounds/nature/howling-wind.mp3", R.drawable.ic_wind),
                Sound("wind-in-trees", "Wind in Trees", "sounds/nature/wind-in-trees.mp3", R.drawable.ic_tree),
                Sound("waterfall", "Waterfall", "sounds/nature/waterfall.mp3", R.drawable.ic_waterfall),
                Sound("walk-in-snow", "Walk in Snow", "sounds/nature/walk-in-snow.mp3", R.drawable.ic_snowflake),
                Sound("walk-on-leaves", "Walk on Leaves", "sounds/nature/walk-on-leaves.mp3", R.drawable.ic_leaf),
                Sound("walk-on-gravel", "Walk on Gravel", "sounds/nature/walk-on-gravel.mp3", R.drawable.ic_stones),
                Sound("droplets", "Droplets", "sounds/nature/droplets.mp3", R.drawable.ic_droplet),
                Sound("jungle", "Jungle", "sounds/nature/jungle.mp3", R.drawable.ic_jungle),
            ),
        ),
        SoundCategory(
            "rain", "Rain", R.drawable.ic_rain,
            listOf(
                Sound("light-rain", "Light Rain", "sounds/rain/light-rain.mp3", R.drawable.ic_rain),
                Sound("heavy-rain", "Heavy Rain", "sounds/rain/heavy-rain.mp3", R.drawable.ic_rain_heavy),
                Sound("thunder", "Thunder", "sounds/rain/thunder.mp3", R.drawable.ic_thunder),
                Sound("rain-on-window", "Rain on Window", "sounds/rain/rain-on-window.mp3", R.drawable.ic_window),
                Sound("rain-on-car-roof", "Rain on Car Roof", "sounds/rain/rain-on-car-roof.mp3", R.drawable.ic_car),
                Sound("rain-on-umbrella", "Rain on Umbrella", "sounds/rain/rain-on-umbrella.mp3", R.drawable.ic_umbrella),
                Sound("rain-on-tent", "Rain on Tent", "sounds/rain/rain-on-tent.mp3", R.drawable.ic_tent),
                Sound("rain-on-leaves", "Rain on Leaves", "sounds/rain/rain-on-leaves.mp3", R.drawable.ic_leaf),
            ),
        ),
        SoundCategory(
            "animals", "Animals", R.drawable.ic_dog,
            listOf(
                Sound("birds", "Birds", "sounds/animals/birds.mp3", R.drawable.ic_bird),
                Sound("seagulls", "Seagulls", "sounds/animals/seagulls.mp3", R.drawable.ic_seagull),
                Sound("crickets", "Crickets", "sounds/animals/crickets.mp3", R.drawable.ic_cricket),
                Sound("wolf", "Wolf", "sounds/animals/wolf.mp3", R.drawable.ic_wolf),
                Sound("owl", "Owl", "sounds/animals/owl.mp3", R.drawable.ic_owl),
                Sound("frog", "Frog", "sounds/animals/frog.mp3", R.drawable.ic_frog),
                Sound("dog-barking", "Dog Barking", "sounds/animals/dog-barking.mp3", R.drawable.ic_dog_bark),
                Sound("horse-gallop", "Horse Gallop", "sounds/animals/horse-gallop.mp3", R.drawable.ic_horse),
                Sound("cat-purring", "Cat Purring", "sounds/animals/cat-purring.mp3", R.drawable.ic_cat),
                Sound("crows", "Crows", "sounds/animals/crows.mp3", R.drawable.ic_crow),
                Sound("whale", "Whale", "sounds/animals/whale.mp3", R.drawable.ic_whale),
                Sound("beehive", "Beehive", "sounds/animals/beehive.mp3", R.drawable.ic_beehive),
                Sound("woodpecker", "Woodpecker", "sounds/animals/woodpecker.mp3", R.drawable.ic_woodpecker),
                Sound("chickens", "Chickens", "sounds/animals/chickens.mp3", R.drawable.ic_chicken),
                Sound("cows", "Cows", "sounds/animals/cows.mp3", R.drawable.ic_cow),
                Sound("sheep", "Sheep", "sounds/animals/sheep.mp3", R.drawable.ic_sheep),
            ),
        ),
        SoundCategory(
            "urban", "Urban", R.drawable.ic_city,
            listOf(
                Sound("highway", "Highway", "sounds/urban/highway.mp3", R.drawable.ic_highway),
                Sound("road", "Road", "sounds/urban/road.mp3", R.drawable.ic_road),
                Sound("ambulance-siren", "Ambulance Siren", "sounds/urban/ambulance-siren.mp3", R.drawable.ic_siren),
                Sound("busy-street", "Busy Street", "sounds/urban/busy-street.mp3", R.drawable.ic_soundwave),
                Sound("crowd", "Crowd", "sounds/urban/crowd.mp3", R.drawable.ic_people),
                Sound("traffic", "Traffic", "sounds/urban/traffic.mp3", R.drawable.ic_traffic),
                Sound("fireworks", "Fireworks", "sounds/urban/fireworks.mp3", R.drawable.ic_sparkle),
            ),
        ),
        SoundCategory(
            "places", "Places", R.drawable.ic_pin,
            listOf(
                Sound("cafe", "Cafe", "sounds/places/cafe.mp3", R.drawable.ic_coffee),
                Sound("airport", "Airport", "sounds/places/airport.mp3", R.drawable.ic_plane),
                Sound("church", "Church", "sounds/places/church.mp3", R.drawable.ic_church),
                Sound("temple", "Temple", "sounds/places/temple.mp3", R.drawable.ic_temple),
                Sound("construction-site", "Construction Site", "sounds/places/construction-site.mp3", R.drawable.ic_construction),
                Sound("underwater", "Underwater", "sounds/places/underwater.mp3", R.drawable.ic_scuba),
                Sound("crowded-bar", "Crowded Bar", "sounds/places/crowded-bar.mp3", R.drawable.ic_beer),
                Sound("night-village", "Night Village", "sounds/places/night-village.mp3", R.drawable.ic_village),
                Sound("subway-station", "Subway Station", "sounds/places/subway-station.mp3", R.drawable.ic_subway),
                Sound("office", "Office", "sounds/places/office.mp3", R.drawable.ic_office),
                Sound("supermarket", "Supermarket", "sounds/places/supermarket.mp3", R.drawable.ic_basket),
                Sound("carousel", "Carousel", "sounds/places/carousel.mp3", R.drawable.ic_carousel),
                Sound("laboratory", "Laboratory", "sounds/places/laboratory.mp3", R.drawable.ic_experiment),
                Sound("laundry-room", "Laundry Room", "sounds/places/laundry-room.mp3", R.drawable.ic_dryer),
                Sound("restaurant", "Restaurant", "sounds/places/restaurant.mp3", R.drawable.ic_restaurant),
                Sound("library", "Library", "sounds/places/library.mp3", R.drawable.ic_book),
            ),
        ),
        SoundCategory(
            "transport", "Transport", R.drawable.ic_car,
            listOf(
                Sound("train", "Train", "sounds/transport/train.mp3", R.drawable.ic_train),
                Sound("inside-a-train", "Inside a Train", "sounds/transport/inside-a-train.mp3", R.drawable.ic_train),
                Sound("airplane", "Airplane", "sounds/transport/airplane.mp3", R.drawable.ic_plane),
                Sound("submarine", "Submarine", "sounds/transport/submarine.mp3", R.drawable.ic_submarine),
                Sound("sailboat", "Sailboat", "sounds/transport/sailboat.mp3", R.drawable.ic_sailboat),
                Sound("rowing-boat", "Rowing Boat", "sounds/transport/rowing-boat.mp3", R.drawable.ic_rowboat),
            ),
        ),
        SoundCategory(
            "things", "Things", R.drawable.ic_toy,
            listOf(
                Sound("keyboard", "Keyboard", "sounds/things/keyboard.mp3", R.drawable.ic_keyboard),
                Sound("typewriter", "Typewriter", "sounds/things/typewriter.mp3", R.drawable.ic_typewriter),
                Sound("paper", "Paper", "sounds/things/paper.mp3", R.drawable.ic_paper),
                Sound("clock", "Clock", "sounds/things/clock.mp3", R.drawable.ic_clock),
                Sound("wind-chimes", "Wind Chimes", "sounds/things/wind-chimes.mp3", R.drawable.ic_chimes),
                Sound("singing-bowl", "Singing Bowl", "sounds/things/singing-bowl.mp3", R.drawable.ic_bowl),
                Sound("ceiling-fan", "Ceiling Fan", "sounds/things/ceiling-fan.mp3", R.drawable.ic_fan),
                Sound("dryer", "Dryer", "sounds/things/dryer.mp3", R.drawable.ic_dryer),
                Sound("slide-projector", "Slide Projector", "sounds/things/slide-projector.mp3", R.drawable.ic_projector),
                Sound("boiling-water", "Boiling Water", "sounds/things/boiling-water.mp3", R.drawable.ic_water_drop),
                Sound("bubbles", "Bubbles", "sounds/things/bubbles.mp3", R.drawable.ic_bubbles),
                Sound("tuning-radio", "Tuning Radio", "sounds/things/tuning-radio.mp3", R.drawable.ic_radio),
                Sound("morse-code", "Morse Code", "sounds/things/morse-code.mp3", R.drawable.ic_morse),
                Sound("washing-machine", "Washing Machine", "sounds/things/washing-machine.mp3", R.drawable.ic_washing_machine),
                Sound("vinyl-effect", "Vinyl Effect", "sounds/things/vinyl-effect.mp3", R.drawable.ic_vinyl),
                Sound("windshield-wipers", "Windshield Wipers", "sounds/things/windshield-wipers.mp3", R.drawable.ic_wiper),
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
