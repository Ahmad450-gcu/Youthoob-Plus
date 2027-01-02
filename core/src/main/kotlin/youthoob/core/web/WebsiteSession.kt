package youthoob.core.web

import kotlinx.serialization.json.JsonPrimitive

/**
 * Sends requests from a page of YouTube's website in which the user has signed in. The session stays in that page: the
 * app hands it a question and gets YouTube's answer, and never sees what the page proves the sign-in with.
 */
interface WebsiteSession {
    val signedIn: Boolean

    /** Waits for the answer to [what], such as "browse". Throws an IOException when the page cannot be reached. */
    fun ask(what: String, body: String): Reply

    /** YouTube has ended the session. */
    fun ended()

    class Reply(val status: Int, val text: String)
}

/** The script that a signed-in page runs to ask YouTube something, the same on Windows and Android. */
object WebsiteScript {
    /** The smallest page that YouTube has. It opens at once, and its requests count as YouTube's own. */
    const val PAGE = "https://www.youtube.com/robots.txt"

    /** Which of the user's channels is chosen, and which of their accounts. Runs on any full page of the website. */
    const val WHO = "window.ytcfg&&ytcfg.get&&ytcfg.get('LOGGED_IN')===true?(ytcfg.get('SESSION_INDEX')||'0')+' '+(ytcfg.get('DELEGATED_SESSION_ID')||''):null"

    /** Calls [reply] in the page with [id], the status, and the text. [who] is what [WHO] said after the sign-in. */
    fun ask(id: Int, what: String, body: String, who: String, reply: String): String {
        val (account, channel) = (who.trim() + " ").split(' ').let { (it[0].ifEmpty { "0" }) to it[1] }
        return """
(async function(){try{
var now=Math.floor(Date.now()/1000),proofs=[];
for(var p of [['SAPISIDHASH','SAPISID'],['SAPISID1PHASH','__Secure-1PAPISID'],['SAPISID3PHASH','__Secure-3PAPISID']]){
 var c=document.cookie.split('; ').find(function(x){return x.startsWith(p[1]+'=')});if(!c)continue;
 var d=await crypto.subtle.digest('SHA-1',new TextEncoder().encode(now+' '+c.slice(p[1].length+1)+' '+location.origin));
 proofs.push(p[0]+' '+now+'_'+Array.from(new Uint8Array(d)).map(function(b){return b.toString(16).padStart(2,'0')}).join(''))}
var h={'Content-Type':'application/json','X-Origin':location.origin,'X-Goog-AuthUser':${quoted(account)}};
if(proofs.length)h.Authorization=proofs.join(' ');
var channel=${quoted(channel)};if(channel)h['X-Goog-PageId']=channel;
var r=await fetch('/youtubei/v1/'+${quoted(what)}+'?prettyPrint=false',{method:'POST',credentials:'include',headers:h,body:${quoted(body)}});
$reply($id,r.status,await r.text())}catch(e){$reply($id,0,String(e))}})()""".trim()
    }

    /** JSON leaves two line breaks alone that end a line in older scripts. */
    private fun quoted(text: String) = JsonPrimitive(text).toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
}
