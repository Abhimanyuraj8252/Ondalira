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
 * Premium progress-bar styles for the video player, designed for watching,
 * not listening: one clean simple line, and the rest in cinema/video
 * language (film strip, marquee bulbs, clapper stripes, editing timeline,
 * storyboard frames, curtain, spotlight, ticket, aperture, captions, red
 * carpet, neon sign, anaglyph 3D, director's monitor, letterbox, golden
 * laurel). Every style keeps the buffered range,
 * chapter stops, skip segments and the A-B loop readable on top of it.
 * Picked from the video player's three-dot (More) menu, the controls
 * drawer's "Video progress" item, or the Player Layout style page — all
 * three write this one setting — and remembered across sessions. Enum
 * names are stored in preferences, so never rename an entry.
 */
enum class VideoProgressStyle(
  @StringRes val title: Int,
  @StringRes val summary: Int,
) {
  CleanLine(
    R.string.video_progress_style_clean_line,
    R.string.video_progress_style_clean_line_summary,
  ),
  CinematicGlow(
    R.string.video_progress_style_cinematic_glow,
    R.string.video_progress_style_cinematic_glow_summary,
  ),
  CinemaReel(
    R.string.video_progress_style_cinema_reel,
    R.string.video_progress_style_cinema_reel_summary,
  ),
  MarqueeLights(
    R.string.video_progress_style_marquee_lights,
    R.string.video_progress_style_marquee_lights_summary,
  ),
  ClapperStripes(
    R.string.video_progress_style_clapper_stripes,
    R.string.video_progress_style_clapper_stripes_summary,
  ),
  EditingTimeline(
    R.string.video_progress_style_editing_timeline,
    R.string.video_progress_style_editing_timeline_summary,
  ),
  StoryboardFrames(
    R.string.video_progress_style_storyboard_frames,
    R.string.video_progress_style_storyboard_frames_summary,
  ),
  VelvetCurtain(
    R.string.video_progress_style_velvet_curtain,
    R.string.video_progress_style_velvet_curtain_summary,
  ),
  SpotlightBeam(
    R.string.video_progress_style_spotlight_beam,
    R.string.video_progress_style_spotlight_beam_summary,
  ),
  TicketStub(
    R.string.video_progress_style_ticket_stub,
    R.string.video_progress_style_ticket_stub_summary,
  ),
  ApertureFocus(
    R.string.video_progress_style_aperture_focus,
    R.string.video_progress_style_aperture_focus_summary,
  ),
  CaptionTrack(
    R.string.video_progress_style_caption_track,
    R.string.video_progress_style_caption_track_summary,
  ),
  RedCarpet(
    R.string.video_progress_style_red_carpet,
    R.string.video_progress_style_red_carpet_summary,
  ),
  NeonCinema(
    R.string.video_progress_style_neon_cinema,
    R.string.video_progress_style_neon_cinema_summary,
  ),
  Anaglyph3D(
    R.string.video_progress_style_anaglyph_3d,
    R.string.video_progress_style_anaglyph_3d_summary,
  ),
  DirectorMonitor(
    R.string.video_progress_style_director_monitor,
    R.string.video_progress_style_director_monitor_summary,
  ),
  Letterbox(
    R.string.video_progress_style_letterbox,
    R.string.video_progress_style_letterbox_summary,
  ),
  GoldenLaurel(
    R.string.video_progress_style_golden_laurel,
    R.string.video_progress_style_golden_laurel_summary,
  ),
  HackerTerminal(
    R.string.video_progress_style_hacker_terminal,
    R.string.video_progress_style_hacker_terminal_summary,
  ),
  HackerMatrix(
    R.string.video_progress_style_hacker_matrix,
    R.string.video_progress_style_hacker_matrix_summary,
  ),
  HackerHud(
    R.string.video_progress_style_hacker_hud,
    R.string.video_progress_style_hacker_hud_summary,
  ),
  HackerGlitch(
    R.string.video_progress_style_hacker_glitch,
    R.string.video_progress_style_hacker_glitch_summary,
  ),
  HackerBinary(
    R.string.video_progress_style_hacker_binary,
    R.string.video_progress_style_hacker_binary_summary,
  ),
  AnimeStarlight(
    R.string.video_progress_style_anime_starlight,
    R.string.video_progress_style_anime_starlight_summary,
  ),
  AnimeSpiritFlame(
    R.string.video_progress_style_anime_spirit_flame,
    R.string.video_progress_style_anime_spirit_flame_summary,
  ),
  AnimeMechaHud(
    R.string.video_progress_style_anime_mecha_hud,
    R.string.video_progress_style_anime_mecha_hud_summary,
  ),
  AnimeIdolMarquee(
    R.string.video_progress_style_anime_idol_marquee,
    R.string.video_progress_style_anime_idol_marquee_summary,
  ),
  AnimeDragonReel(
    R.string.video_progress_style_anime_dragon_reel,
    R.string.video_progress_style_anime_dragon_reel_summary,
  ),
  MangaInkPanel(
    R.string.video_progress_style_manga_ink_panel,
    R.string.video_progress_style_manga_ink_panel_summary,
  ),
  MangaSpeedFrame(
    R.string.video_progress_style_manga_speed_frame,
    R.string.video_progress_style_manga_speed_frame_summary,
  ),
  MangaScreentone(
    R.string.video_progress_style_manga_screentone,
    R.string.video_progress_style_manga_screentone_summary,
  ),
  MangaSpeechCaption(
    R.string.video_progress_style_manga_speech_caption,
    R.string.video_progress_style_manga_speech_caption_summary,
  ),
  MangaActionBurst(
    R.string.video_progress_style_manga_action_burst,
    R.string.video_progress_style_manga_action_burst_summary,
  ),
}
