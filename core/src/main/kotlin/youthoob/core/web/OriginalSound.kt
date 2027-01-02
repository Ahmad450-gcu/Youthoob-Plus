package youthoob.core.web

/**
 * For YouTube's own player, which starts in the language of the account or the device. This puts it back to the original once
 * for each video, so that another choice in YouTube's menu stays.
 */
const val ORIGINAL_SOUND = """(function(){try{var p=document.getElementById('movie_player');if(!p||!p.getAvailableAudioTracks||!p.getVideoData||p.classList.contains('ad-showing'))return;
var v=p.getVideoData().video_id,t=p.getAvailableAudioTracks()||[];if(!v||window.youthoobSound==v||t.length<2)return;
var o=t.find(function(x){return /\.4$/.test(x.getLanguageInfo().id)});window.youthoobSound=v;if(o&&p.getAudioTrack().id!=o.id)p.setAudioTrack(o)}catch(e){}})()"""
