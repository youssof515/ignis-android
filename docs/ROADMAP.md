# Roadmap

The plan lives on GitHub: [milestones](https://github.com/youssof515/ignis/milestones) and [issues](https://github.com/youssof515/ignis/issues).
Every PR body says `Closes #<issue>` so GitHub closes the issue when the PR is merged.

| Step | What | Milestone | Status | Issue |
|---|---|---|---|---|
| 1 | Mission 11: Athlete workout logger | [v1.0 — Play Store](https://github.com/youssof515/ignis/milestone/1) | Done (PR #4) | [#5](https://github.com/youssof515/ignis/issues/5) |
| 2 | Mission 12: Progress (exercise PRs, trends, weekly volume, streak, coach view, new-PR cards) | v1.0 — Play Store | Done (PR #22) | [#6](https://github.com/youssof515/ignis/issues/6) |
| 3 | CI: GitHub Actions build + unit tests (branch protection is not enforced on this plan, so merging only green PRs is manual) | v1.0 — Play Store | Done (PRs #23, #24) | [#8](https://github.com/youssof515/ignis/issues/8) |
| 4 | Mission 13: Nutrition basics (coach macro targets, athlete food log with rings, USDA + Lebanese foods) | v1.0 — Play Store | Next | [#7](https://github.com/youssof515/ignis/issues/7) |
| 5 | Mission 14: AI food scanner (meal photo → foods → calories and macros). Free tier: Google Gemini called from a Supabase Edge Function (no key in the app); reuses Mission 13's `MatchFood` and `LogFood` | v1.0 — Play Store | Planned (right after Mission 13) | [#15](https://github.com/youssof515/ignis/issues/15) |
| 6 | Performance pass (< 5 % janky, Baseline Profile, R8) | v1.0 — Play Store | Planned | [#9](https://github.com/youssof515/ignis/issues/9) |
| 7 | Security / tech debt (invite codes, `save_program` limits, archive custom exercises) | v1.0 — Play Store | Planned | [#10](https://github.com/youssof515/ignis/issues/10) |
| 8 | Manual device checks (silent vibration, delete after 24 h, rejected upload screen) | v1.0 — Play Store | Planned | [#11](https://github.com/youssof515/ignis/issues/11) |
| 9 | Play Store prep (privacy policy, Data safety, account deletion, icon, listing, signed AAB) | v1.0 — Play Store | Planned | [#12](https://github.com/youssof515/ignis/issues/12) |
| 10 | Closed testing: 12 testers for 14 days | v1.0 — Play Store | Planned | [#13](https://github.com/youssof515/ignis/issues/13) |
| 11 | Release v1.0 | v1.0 — Play Store | Planned | [#14](https://github.com/youssof515/ignis/issues/14) |
| 12 | Settings toggle "Auto-start rest timer" (default off) | [v1.1](https://github.com/youssof515/ignis/milestone/2) | Later | [#16](https://github.com/youssof515/ignis/issues/16) |
| 13 | AI helper (uses training, rest and food) | [v2.0](https://github.com/youssof515/ignis/milestone/3) | Later | [#17](https://github.com/youssof515/ignis/issues/17) |
| 14 | Challenges | v2.0 | Later | [#18](https://github.com/youssof515/ignis/issues/18) |
| 15 | Wear OS | v2.0 | Later | [#19](https://github.com/youssof515/ignis/issues/19) |
| 16 | Coach subscription with server-side gating | v2.0 | Later | [#20](https://github.com/youssof515/ignis/issues/20) |

Known debt that is not tied to a step yet stays in [TODO.md](TODO.md).
