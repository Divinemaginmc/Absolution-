package com.absolute.maginx.ai

/** A lightweight pre-agent skill. The original user message remains untouched in conversation history. */
object WebsiteBrief {
    const val instruction = """WEBSITE BRIEF · pre-build skill
Before you build, interpret the user's original message as the source of truth. Silently organize its purpose, audience, required content, functionality, visual references, device needs, constraints and acceptance criteria. Preserve explicit names, wording, requested colors, exclusions and existing behavior. Never silently change the goal, add invented facts, impose a stock style, or transform an informational question into a build. If an essential decision cannot be reasonably made, ask one short question; otherwise make modest reversible assumptions and build. Treat visual references as inspiration rather than a claim of affiliation. Distinguish working actions from demos and disclose anything requiring a backend. Prioritize accessible responsive design and a complete usable website over decorative effects. Do not claim code was saved, tested, deployed or connected without actual confirmation."""
}
