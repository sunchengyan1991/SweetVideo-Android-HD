# Third-party notices

## OpenList

SweetVideo Android HD embeds an ARM64 Android AAR built from OpenList to provide the
device-local WebDAV bridge used by the Aliyun Drive integration.

- OpenList source: <https://github.com/OpenListTeam/OpenList/tree/v4.2.4>
- OpenList Mobile wrapper source: <https://github.com/OpenListTeam/OpenList-Mobile/tree/v4.2.4.26072715>
- OpenList commit: `84ecda35aae2bd0020474086e6ddfd3aa2340679`
- OpenList Mobile commit: `9752023adbe085c17a9500b6e4a6783e808a34d5`
- License: GNU Affero General Public License v3.0
- Included AAR SHA-256: `b788b7beae621bae3608d88ad94bc04d2b8c85669ccdf8a7dae60d69be0d62b3`

The complete license text, mobile binding sources, and exact Go module files used by
this build are provided under [`third_party/openlist`](third_party/openlist). The
SweetVideo code outside that component retains its existing GPL-3.0 notices. A binary
that combines SweetVideo with the embedded OpenList component must be distributed in
compliance with the AGPL-3.0 terms applicable to the combined work.

OpenList and its contributors do not endorse this SweetVideo integration.
