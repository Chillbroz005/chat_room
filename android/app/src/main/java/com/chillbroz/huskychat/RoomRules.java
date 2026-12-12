package com.chillbroz.huskychat;
final class RoomRules {
    static boolean muted(long until, long now) { return until > now; }
    static boolean alert(boolean enabled, long until, long now, boolean mentionOverride, boolean mentioned) {
        return enabled && (!muted(until, now) || (mentionOverride && mentioned));
    }
    static boolean preview(boolean enabled, boolean locked) { return enabled && !locked; }
    static int compare(boolean pinnedA,long activityA,long createdA,String idA,boolean pinnedB,long activityB,long createdB,String idB) {
        if(pinnedA != pinnedB) return pinnedA ? -1 : 1;
        int result=Long.compare(activityB,activityA);
        if(result==0) result=Long.compare(createdB,createdA);
        return result==0 ? idA.compareTo(idB) : result;
    }
    static boolean mentioned(String text,String name) {
        if(name==null||name.isEmpty())return false;
        return java.util.regex.Pattern.compile("(?<![\\p{L}\\p{N}_])@"+java.util.regex.Pattern.quote(name)+"(?![\\p{L}\\p{N}_])",java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.UNICODE_CASE).matcher(text==null?"":text).find();
    }
}
