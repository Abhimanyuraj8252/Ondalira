// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import java.net.URI
import java.security.KeyFactory
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class CatalogPayload(val api: Int, val revision: Int, val packages: List<String>)

internal data class SignedCatalog(val signer: String, val revision: Int, val actions: List<PlayerAction>) {
  companion object {
    const val LIMIT = 131072
    fun validUrl(url: String): Boolean = runCatching {
      val uri = URI(url)
      url.length <= 512 && uri.scheme == "https" && uri.rawAuthority == "raw.githubusercontent.com" &&
        uri.rawQuery == null && uri.rawFragment == null && uri.rawPath.matches(Regex("/[A-Za-z0-9._/-]+")) &&
        uri.rawPath.drop(1).split('/').let { it.size >= 4 && it.none { s -> s in listOf("", ".", "..") } }
    }.getOrDefault(false)

    fun verify(raw: String, pin: String): SignedCatalog {
      require(raw.encodeToByteArray().size <= LIMIT && pin.matches(Regex("[0-9a-f]{64}")))
      val parts = raw.split('\n', limit = 3)
      require(parts.size == 3 && parts[0].length <= 1024 && parts[1].length <= 1024)
      val decoder = Base64.getDecoder()
      val der = decoder.decode(parts[0])
      require(ActionPackage.hash(der) == pin)
      val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der)) as RSAPublicKey
      require(key.modulus.bitLength() in 2048..4096)
      val verifier = Signature.getInstance("SHA256withRSA")
      verifier.initVerify(key)
      verifier.update(parts[2].encodeToByteArray())
      require(verifier.verify(decoder.decode(parts[1])))
      val payload = Json.decodeFromString<CatalogPayload>(parts[2])
      require(payload.api == 1 && payload.revision > 0 && payload.packages.size in 1..12)
      val actions = payload.packages.map { ActionPackage.read(decoder.decode(it)) }
      require(actions.distinctBy { it.id }.size == actions.size)
      return SignedCatalog(pin, payload.revision, actions)
    }
  }
}
