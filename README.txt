Two different files are both called build.gradle.kts. Keep them apart:

Folder "1 - repo root (top level)":
  build.gradle.kts  ->  upload on the repo's MAIN page (top level, next to settings.gradle.kts)
                        This is the short one (5 lines). It fixes the broken build.

Folder "2 - app folder":
  build.gradle.kts    ->  open the "app" folder in the repo, then upload
  proguard-rules.pro  ->  same "app" folder

If proguard-rules.pro is also sitting at the top level of the repo, you can delete it there (it does no harm).
Do NOT upload this README.
