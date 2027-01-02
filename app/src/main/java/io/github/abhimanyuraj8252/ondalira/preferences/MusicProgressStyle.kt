/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.preferences

import androidx.annotation.StringRes
import io.github.abhimanyuraj8252.ondalira.R

/**
 * Premium progress-bar styles for the music player. Picked from the player's
 * three-dot menu (like the visualizer style) and remembered across sessions.
 * Enum names are stored in preferences, so never rename an entry: the 2027 set
 * (Comet Trail, Equalizer Blocks, Vinyl Groove, Liquid Wave, Diamond Chain,
 * Dot Matrix, Neon Tube, Ribbon Gradient, Flame Ember, Crystal Shards,
 * Heartbeat Pulse, Braided Rope — in entry order) replaced every earlier look
 * under the same stored names, so an old pick lands on a new style, never a
 * reset. The v10 round added Clean Line (the one simple style, listed
 * first) plus Piano Keys, Mountain Trail, Constellation, Film Strip and
 * Metro Line under fresh stored names — eighteen styles in all.
 */
enum class MusicProgressStyle(
  @StringRes val title: Int,
  @StringRes val summary: Int,
) {
  CleanLine(
    R.string.music_progress_style_clean_line,
    R.string.music_progress_style_clean_line_summary,
  ),
  AuroraRibbon(
    R.string.music_progress_style_aurora_ribbon,
    R.string.music_progress_style_aurora_ribbon_summary,
  ),
  NeonPulse(
    R.string.music_progress_style_neon_pulse,
    R.string.music_progress_style_neon_pulse_summary,
  ),
  LiquidGlass(
    R.string.music_progress_style_liquid_glass,
    R.string.music_progress_style_liquid_glass_summary,
  ),
  VelvetWave(
    R.string.music_progress_style_velvet_wave,
    R.string.music_progress_style_velvet_wave_summary,
  ),
  CrystalSegments(
    R.string.music_progress_style_crystal_segments,
    R.string.music_progress_style_crystal_segments_summary,
  ),
  PearlDots(
    R.string.music_progress_style_pearl_dots,
    R.string.music_progress_style_pearl_dots_summary,
  ),
  GoldenThread(
    R.string.music_progress_style_golden_thread,
    R.string.music_progress_style_golden_thread_summary,
  ),
  MirrorBars(
    R.string.music_progress_style_mirror_bars,
    R.string.music_progress_style_mirror_bars_summary,
  ),
  CometTrail(
    R.string.music_progress_style_comet_trail,
    R.string.music_progress_style_comet_trail_summary,
  ),
  OrbitRings(
    R.string.music_progress_style_orbit_rings,
    R.string.music_progress_style_orbit_rings_summary,
  ),
  SilkGradient(
    R.string.music_progress_style_silk_gradient,
    R.string.music_progress_style_silk_gradient_summary,
  ),
  MinimalLine(
    R.string.music_progress_style_minimal_line,
    R.string.music_progress_style_minimal_line_summary,
  ),
  PianoKeys(
    R.string.music_progress_style_piano_keys,
    R.string.music_progress_style_piano_keys_summary,
  ),
  MountainTrail(
    R.string.music_progress_style_mountain_trail,
    R.string.music_progress_style_mountain_trail_summary,
  ),
  Constellation(
    R.string.music_progress_style_constellation,
    R.string.music_progress_style_constellation_summary,
  ),
  FilmStrip(
    R.string.music_progress_style_film_strip,
    R.string.music_progress_style_film_strip_summary,
  ),
  MetroLine(
    R.string.music_progress_style_metro_line,
    R.string.music_progress_style_metro_line_summary,
  ),
  HackerTerminal(
    R.string.music_progress_style_hacker_terminal,
    R.string.music_progress_style_hacker_terminal_summary,
  ),
  HackerMatrix(
    R.string.music_progress_style_hacker_matrix,
    R.string.music_progress_style_hacker_matrix_summary,
  ),
  HackerCircuit(
    R.string.music_progress_style_hacker_circuit,
    R.string.music_progress_style_hacker_circuit_summary,
  ),
  HackerGlitch(
    R.string.music_progress_style_hacker_glitch,
    R.string.music_progress_style_hacker_glitch_summary,
  ),
  HackerBinary(
    R.string.music_progress_style_hacker_binary,
    R.string.music_progress_style_hacker_binary_summary,
  ),
  AnimeStarWand(
    R.string.music_progress_style_anime_star_wand,
    R.string.music_progress_style_anime_star_wand_summary,
  ),
  AnimeSpiritFlame(
    R.string.music_progress_style_anime_spirit_flame,
    R.string.music_progress_style_anime_spirit_flame_summary,
  ),
  AnimeIdolStage(
    R.string.music_progress_style_anime_idol_stage,
    R.string.music_progress_style_anime_idol_stage_summary,
  ),
  AnimeMechaGauge(
    R.string.music_progress_style_anime_mecha_gauge,
    R.string.music_progress_style_anime_mecha_gauge_summary,
  ),
  AnimeKawaiiHearts(
    R.string.music_progress_style_anime_kawaii_hearts,
    R.string.music_progress_style_anime_kawaii_hearts_summary,
  ),
  MangaInkStroke(
    R.string.music_progress_style_manga_ink_stroke,
    R.string.music_progress_style_manga_ink_stroke_summary,
  ),
  MangaSpeedLines(
    R.string.music_progress_style_manga_speed_lines,
    R.string.music_progress_style_manga_speed_lines_summary,
  ),
  MangaPanelFrame(
    R.string.music_progress_style_manga_panel_frame,
    R.string.music_progress_style_manga_panel_frame_summary,
  ),
  MangaScreentone(
    R.string.music_progress_style_manga_screentone,
    R.string.music_progress_style_manga_screentone_summary,
  ),
  MangaSpeechBubble(
    R.string.music_progress_style_manga_speech_bubble,
    R.string.music_progress_style_manga_speech_bubble_summary,
  ),
}
