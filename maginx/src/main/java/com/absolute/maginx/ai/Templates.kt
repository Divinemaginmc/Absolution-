package com.absolute.maginx.ai

/**
 * Image templates for the Images screen. Previews are pre-rendered by CI into assets/tpl/<id>.jpg
 * (see .github/workflows/build-apk.yml, step "MAGIN X - template previews"); the phone fills any gaps
 * itself, one at a time, and every tile has a gradient + emoji fallback so nothing is ever blank.
 *
 * Keep one template per line in exactly this format — the CI script parses it:
 *   T(<id>, <name>, <emoji>, Cat.<X>, <prompt>), each value in double quotes
 */
enum class Cat(val label: String) { TRENDING("Trending"), TEMPLATES("Templates"), STYLES("Styles") }

data class Template(val id: String, val name: String, val emoji: String, val cat: Cat, val prompt: String) {
    /** Stable gradient for the fallback tile. */
    val colors: Pair<Long, Long>
        get() {
            val palette = listOf(
                0xFF3A1C71 to 0xFFD76D77, 0xFF0F2027 to 0xFF2C5364, 0xFF42275A to 0xFF734B6D, 0xFF134E5E to 0xFF71B280,
                0xFF1F1C2C to 0xFF928DAB, 0xFF4B1248 to 0xFFF0C27B, 0xFF0B486B to 0xFFF56217, 0xFF200122 to 0xFF6F0000,
                0xFF16222A to 0xFF3A6073, 0xFF5A3F37 to 0xFF2C7744, 0xFF1A2980 to 0xFF26D0CE, 0xFF614385 to 0xFF516395
            )
            return palette[(id.hashCode() and 0x7fffffff) % palette.size]
        }
    val seed: Int get() = (id.hashCode() and 0x7fff) + 11
}

private fun T(id: String, name: String, emoji: String, cat: Cat, prompt: String) = Template(id, name, emoji, cat, prompt)

object Templates {
    val all: List<Template> = listOf(
        // ------------------------------------------------------------ Trending
        T("anime_hunter", "Anime hunter", "🗡️", Cat.TRENDING, "anime portrait of a dark-haired hunter with glowing violet eyes and a black shadow aura, korean manhwa style, dramatic lighting, detailed"),
        T("cyber_tokyo", "Cyberpunk Tokyo", "🌃", Cat.TRENDING, "cyberpunk Tokyo at night, Shibuya crossing in the rain, neon kanji signs, flying cars, reflections, cinematic"),
        T("clay_figure", "Clay figure", "🧸", Cat.TRENDING, "cute claymation figure of a smiling robot, pastel background, soft studio light, 3d render"),
        T("action_figure", "Action figure box", "🦸", Cat.TRENDING, "collectible action figure of a gamer in a toy blister box with accessories, product photo"),
        T("pixar_style", "3D cartoon", "🎬", Cat.TRENDING, "3d animated movie style character, a curious kid explorer, big expressive eyes, vibrant colors"),
        T("lego_scene", "Brick world", "🧱", Cat.TRENDING, "toy brick diorama of a busy Akihabara street in Tokyo, colorful plastic bricks, tilt-shift photo"),
        T("pet_royal", "Royal pet portrait", "👑", Cat.TRENDING, "renaissance oil portrait of a dog dressed as a king with crown and velvet cape, museum lighting"),
        T("future_self", "Future me", "🚀", Cat.TRENDING, "astronaut portrait in a futuristic space station window, earth behind, cinematic rim light"),
        T("mini_world", "Tiny world", "🔍", Cat.TRENDING, "miniature tiny people building a city on a desk keyboard, macro photography, shallow depth of field"),
        T("neon_samurai", "Neon samurai", "⚔️", Cat.TRENDING, "samurai warrior in a neon-lit alley, rain, glowing katana, synthwave colors, dramatic"),
        T("fantasy_hero", "Fantasy hero", "🐉", Cat.TRENDING, "epic fantasy hero standing on a cliff facing a dragon at sunset, painterly, highly detailed"),
        T("cozy_room", "Cozy game room", "🎮", Cat.TRENDING, "cozy gamer bedroom at night, rgb lights, rain on window, plants, isometric 3d illustration"),
        T("sakura_fuji", "Sakura dream", "🌸", Cat.TRENDING, "surreal Mount Fuji under a giant glowing moon, cherry blossom petals floating over a red torii gate, dreamy colors"),
        T("glass_logo", "Liquid glass", "💎", Cat.TRENDING, "abstract liquid glass shapes floating, iridescent, deep blue and purple, ultra smooth 3d render"),
        T("comic_panel", "Comic hero", "💥", Cat.TRENDING, "comic book panel of a superhero landing in a city street, bold ink lines, halftone dots, action"),
        T("vaporwave", "Vaporwave", "🌴", Cat.TRENDING, "vaporwave sunset with palm trees, greek statue, grid floor, pink and teal, retro aesthetic"),
        T("steampunk", "Steampunk city", "⚙️", Cat.TRENDING, "steampunk flying city with brass gears and airships, golden hour, intricate detail"),
        T("underwater", "Underwater kingdom", "🐠", Cat.TRENDING, "underwater coral kingdom with glowing jellyfish and a sunken palace, light rays, fantasy"),
        T("space_cat", "Space cat", "🐱", Cat.TRENDING, "cute cat astronaut floating among planets and stars, digital painting, whimsical"),
        T("chibi", "Chibi sticker", "🍡", Cat.TRENDING, "chibi character of a happy student with headphones, kawaii sticker style, white outline"),

        // ------------------------------------------------------------ Templates (practical)
        T("profile_pic", "Profile picture", "🙂", Cat.TEMPLATES, "stylish profile picture avatar of a confident young person, smooth gradient background, soft light"),
        T("logo_mark", "Logo", "🔷", Cat.TEMPLATES, "minimal modern logo mark for a tech brand, flat vector, centered, white background"),
        T("wallpaper", "Phone wallpaper", "📱", Cat.TEMPLATES, "abstract flowing waves phone wallpaper, deep blue and violet, glossy, minimal"),
        T("birthday_card", "Birthday card", "🎂", Cat.TEMPLATES, "colourful birthday card illustration with balloons, cake and confetti, joyful"),
        T("yt_thumb", "YouTube thumbnail", "▶️", Cat.TEMPLATES, "bold youtube thumbnail background, explosive colors, dramatic lighting, high contrast"),
        T("event_poster", "Event poster", "🎤", Cat.TEMPLATES, "retro concert poster with a singer silhouette, bold shapes, grain texture, space for text"),
        T("tattoo", "Tattoo design", "🖋️", Cat.TEMPLATES, "fine line tattoo design of a lion and roses, black ink on white paper"),
        T("interior", "Room makeover", "🛋️", Cat.TEMPLATES, "cozy modern living room interior, warm lights, plants, wooden floor, magazine photo"),
        T("product_shot", "Product shot", "📦", Cat.TEMPLATES, "premium product photo of a perfume bottle on a stone pedestal, studio light, reflections"),
        T("ramen_photo", "Food photo", "🍜", Cat.TEMPLATES, "steaming bowl of tonkotsu ramen with chashu, soft egg and nori, food photography, warm light"),
        T("book_cover", "Book cover", "📚", Cat.TEMPLATES, "mysterious fantasy book cover with a lone traveler and a glowing forest, epic, space for title"),
        T("album_cover", "Album cover", "💿", Cat.TEMPLATES, "moody album cover art, silhouette under a red streetlight, film grain, artistic"),
        T("game_icon", "App icon", "🕹️", Cat.TEMPLATES, "glossy mobile game app icon of a fire sword, rounded square, vibrant 3d"),
        T("emoji_pack", "Custom emoji", "😎", Cat.TEMPLATES, "custom 3d emoji of a cool face with sunglasses, glossy, white background"),
        T("business_card", "Business card", "💼", Cat.TEMPLATES, "elegant business card design mockup, dark marble and gold, minimal luxury"),
        T("infographic", "Infographic", "📊", Cat.TEMPLATES, "clean flat infographic illustration about saving money, icons and charts, pastel colors"),
        T("coloring_page", "Colouring page", "🖍️", Cat.TEMPLATES, "kids colouring page of an elephant in a jungle, clean black outlines, white background"),
        T("meme_bg", "Meme template", "🤣", Cat.TEMPLATES, "funny surprised cat looking at camera, meme style photo, bright"),
        T("banner", "Channel banner", "🖼️", Cat.TEMPLATES, "wide gaming channel banner background, neon purple and cyan, abstract tech shapes"),
        T("character_sheet", "Character design", "🧝", Cat.TEMPLATES, "character design sheet of a futuristic samurai warrior, front and side view, concept art"),

        // ------------------------------------------------------------ Styles
        T("st_watercolor", "Watercolor", "🎨", Cat.STYLES, "a lighthouse by the sea, loose watercolor illustration, paper texture, soft washes"),
        T("st_oil", "Oil painting", "🖌️", Cat.STYLES, "a market woman selling mangoes, classical oil painting, dramatic chiaroscuro lighting"),
        T("st_pixel", "Pixel art", "👾", Cat.STYLES, "a knight in a forest, 16-bit pixel art, vibrant colours, retro game scene"),
        T("st_sketch", "Pencil sketch", "✏️", Cat.STYLES, "an old man smiling, detailed graphite pencil sketch, cross hatching, paper"),
        T("st_ukiyoe", "Ukiyo-e", "🌊", Cat.STYLES, "a great wave crashing near a fishing boat, ukiyo-e japanese woodblock print"),
        T("st_lowpoly", "Low poly", "🔺", Cat.STYLES, "a fox in a meadow, low poly 3d art, geometric facets, soft pastel lighting"),
        T("st_neon", "Neon line", "💡", Cat.STYLES, "a tiger head made of glowing neon lines on a dark brick wall"),
        T("st_papercut", "Paper cut", "✂️", Cat.STYLES, "a mountain landscape with layered paper cut art, depth, soft shadows, pastel"),
        T("st_graffiti", "Graffiti", "🖍", Cat.STYLES, "the word HYPE as colorful street graffiti on a concrete wall, spray paint drips"),
        T("st_cinematic", "Cinematic", "🎥", Cat.STYLES, "a lone rider crossing a desert, cinematic film still, anamorphic lens, golden hour"),
        T("st_noir", "Film noir", "🕵️", Cat.STYLES, "a detective under a streetlight in the rain, black and white film noir, high contrast"),
        T("st_isometric", "Isometric", "🏙️", Cat.STYLES, "a tiny coffee shop, isometric 3d illustration, cute, soft colors"),
        T("st_sumie", "Sumi-e ink", "🖌️", Cat.STYLES, "a lone crane flying over misty mountains and a pagoda, japanese sumi-e ink wash painting, minimal"),
        T("st_stained", "Stained glass", "⛪", Cat.STYLES, "a phoenix rising, stained glass window art, glowing colors, lead lines"),
        T("st_vector", "Flat vector", "🟦", Cat.STYLES, "a cyclist in the city, flat vector illustration, bold simple shapes, limited palette"),
        T("st_chalk", "Chalkboard", "🧑‍🏫", Cat.STYLES, "a rocket launching, chalk drawing on a blackboard, hand drawn"),
        T("st_origami", "Origami", "🦢", Cat.STYLES, "an origami crane flock flying over paper mountains, folded paper art, studio light"),
        T("st_mosaic", "Mosaic", "🧩", Cat.STYLES, "a sunflower, ancient roman mosaic tiles, rich colors"),
        T("st_glitch", "Glitch art", "📺", Cat.STYLES, "a portrait dissolving into digital glitch art, rgb split, scanlines"),
        T("st_baroque", "Baroque", "🏛️", Cat.STYLES, "an angel among clouds, baroque painting, gold light, dramatic composition")
    )

    fun of(cat: Cat): List<Template> = all.filter { it.cat == cat }
}
