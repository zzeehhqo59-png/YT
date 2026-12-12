# Licensing and upstream source

The YT source in this repository is provided under GPL-3.0-or-later. See LICENSE for the GPL version 3 text.

YT uses NewPipeExtractor (GPL-3.0-or-later), maintained by NewPipe e.V. and upstream contributors. Its unmodified source and original copyright notices are available at https://github.com/TeamNewPipe/NewPipeExtractor/tree/v0.27.1 . The pinned dependency is recorded in gradle/libs.versions.toml. This repository and its Git history contain the YT corresponding application source and build instructions. Preserve all upstream notices. Before a production distribution, audit all resolved transitive dependencies and package their required notices with the release.

Other libraries (AndroidX, Kotlin, OkHttp, Coil and dependencies) retain their respective licenses. YT is an independent client and is not affiliated with YouTube or Google.
