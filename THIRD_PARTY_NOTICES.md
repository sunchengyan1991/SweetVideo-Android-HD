# Third-party notices

## OpenList

SweetVideo Android HD embeds an ARM64 Android AAR built from OpenList to provide the
device-local read-only bridge used by the Aliyun Drive and experimental QuarkTV
integrations. Users do not provide WebDAV credentials for either embedded provider.

- OpenList source: <https://github.com/OpenListTeam/OpenList/tree/v4.2.4>
- OpenList Mobile wrapper source: <https://github.com/OpenListTeam/OpenList-Mobile/tree/v4.2.4.26072715>
- OpenList commit: `84ecda35aae2bd0020474086e6ddfd3aa2340679`
- OpenList Mobile commit: `9752023adbe085c17a9500b6e4a6783e808a34d5`
- License: GNU Affero General Public License v3.0
- Provider drivers explicitly imported by the wrapper: `AliyundriveOpen`, `QuarkTV`
- QuarkTV local patch: force the third-party token exchange endpoint from HTTP to HTTPS
  expose the provider thumbnail URL through OpenList's standard thumbnail interface, and
  deterministically prefer the 1080p-class transcoded stream before lighter fallbacks
- Included AAR SHA-256: `14c3ab8b7ae2ec0100cbff8ed6029647918c0fb30763bb0f76f51e6d3778b132`

The complete license text, mobile binding sources, and exact Go module files used by
this build are provided under [`third_party/openlist`](third_party/openlist). The
SweetVideo code outside that component retains its existing GPL-3.0 notices. A binary
that combines SweetVideo with the embedded OpenList component must be distributed in
compliance with the AGPL-3.0 terms applicable to the combined work.

OpenList and its contributors do not endorse this SweetVideo integration.
