package com.ssalab.logger.data;

import com.ssalab.logger.ui.ActivityPresentation;
import java.util.Locale;

/* JADX INFO: loaded from: classes8.dex */
public final class ActivityStateFilter {
    private static final long ACTIVITY_CONFIRM_MS = 650;
    private static final int ACTIVITY_CONFIRM_PACKETS = 3;
    public static final String FALLING = "Falling";
    private static final long LEGACY_CONFIRM_MS = 800;
    public static final String LYING = "Lying";
    private static final long MAX_GAP_MS = 1500;
    private static final long MIN_FALL_HOLD_MS = 2000;
    public static final String TRANSITION = "Transition";
    private final Streak activity;
    private final Streak fall;
    private String stable = TRANSITION;
    private long lastAt = -1;
    private long fallStartedAt = -1;
    private RecognitionResult last = RecognitionResult.waiting();

    private static final class Streak {
        int count;
        long countedAt;
        String label;
        long since;

        private Streak() {
            this.label = "";
        }

        void clear() {
            this.label = "";
            this.count = 0;
            this.countedAt = -1L;
            this.since = -1L;
        }

        void offer(String str, long j) {
            if (str.equals(this.label)) {
                if (j - this.countedAt >= 40) {
                    this.count++;
                    this.countedAt = j;
                    return;
                }
                return;
            }
            this.label = str;
            this.count = 1;
            this.countedAt = j;
            this.since = j;
        }

        boolean ready(int i, long j, long j2) {
            return this.count >= i && j2 - this.since >= j;
        }
    }

    public ActivityStateFilter() {
        this.activity = new Streak();
        this.fall = new Streak();
    }

    private RecognitionResult accept(String str, float f, long j, boolean z) {
        if (j < 0 || (this.lastAt >= 0 && j < this.lastAt)) {
            return this.last;
        }
        if (this.lastAt >= 0 && j - this.lastAt > MAX_GAP_MS) {
            if (this.fallStartedAt < 0 || j - this.fallStartedAt >= MIN_FALL_HOLD_MS) {
                reset();
            } else {
                this.activity.clear();
                this.fall.clear();
            }
        }
        this.lastAt = j;
        String strNormalize = normalize(str);
        boolean zValidPercent = RecognitionResult.validPercent(f);
        float f2 = zValidPercent ? f : -1.0f;
        boolean z2 = false;
        boolean z3 = z || (zValidPercent && f >= 62.0f);
        boolean z4 = this.fallStartedAt >= 0 && j - this.fallStartedAt < MIN_FALL_HOLD_MS;
        if (!FALLING.equals(strNormalize) || (!z && (!zValidPercent || f < 60.0f))) {
            this.fall.clear();
        } else {
            this.fall.offer(strNormalize, j);
            if (this.fall.ready(2, 250L, j)) {
                if (!FALLING.equals(this.stable)) {
                    this.fallStartedAt = j;
                }
                this.stable = FALLING;
                this.activity.clear();
                return result(FALLING, f2, strNormalize, f2, j, RecognitionResult.Reason.STABLE);
            }
            strNormalize = strNormalize;
            f2 = f2;
        }
        if (strNormalize.isEmpty() || !z3 || TRANSITION.equals(strNormalize)) {
            this.activity.clear();
            if (z4) {
                return result(FALLING, -1.0f, strNormalize, f2, j, RecognitionResult.Reason.FALL_HELD);
            }
            if (TRANSITION.equals(strNormalize) && z3) {
                z2 = true;
            }
            return result(TRANSITION, z2 ? f2 : -1.0f, strNormalize, f2, j, z2 ? RecognitionResult.Reason.MODEL_TRANSITION : RecognitionResult.Reason.UNCERTAIN);
        }
        if (strNormalize.equals(this.stable) && strNormalize.equals(this.last.label)) {
            this.activity.clear();
            return result(this.stable, f2, strNormalize, f2, j, RecognitionResult.Reason.STABLE);
        }
        this.activity.offer(strNormalize, j);
        if (z4) {
            return result(FALLING, -1.0f, strNormalize, f2, j, RecognitionResult.Reason.FALL_HELD);
        }
        String str2 = strNormalize;
        float f3 = f2;
        if (!FALLING.equals(str2)) {
            if (this.activity.ready(3, z ? LEGACY_CONFIRM_MS : ACTIVITY_CONFIRM_MS, j)) {
                this.stable = str2;
                this.fallStartedAt = -1L;
                this.activity.clear();
                return result(this.stable, f3, str2, f3, j, RecognitionResult.Reason.STABLE);
            }
        }
        return result(TRANSITION, -1.0f, str2, f3, j, RecognitionResult.Reason.CONFIRMING);
    }

    public static boolean isCollectable(String str) {
        String strNormalize = normalize(str);
        return (strNormalize.isEmpty() || TRANSITION.equals(strNormalize)) ? false : true;
    }

    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    /* JADX WARN: Code duplicated, block: B:194:0x0306  */
    public static String normalize(String str) {
        if (str == null) {
            return "";
        }
        byte b = 32;
        String strReplace = str.trim().replace('_', ' ').replace('-', ' ').toLowerCase(Locale.ROOT).replace(" ", "").replace("\t", "");
        switch (strReplace.hashCode()) {
            case -2118782127:
                if (strReplace.equals("slither")) {
                    b = 36;
                } else {
                    b = -1;
                }
                break;
            case -2102665361:
                if (strReplace.equals("climbingladder")) {
                    b = 19;
                } else {
                    b = -1;
                }
                break;
            case -2050799252:
                if (strReplace.equals("downstairs")) {
                    b = 44;
                } else {
                    b = -1;
                }
                break;
            case -1897319183:
                if (strReplace.equals("standup")) {
                    b = 51;
                } else {
                    b = -1;
                }
                break;
            case -1819560621:
                if (strReplace.equals("lowcrawl")) {
                    b = 38;
                } else {
                    b = -1;
                }
                break;
            case -1798859023:
                if (strReplace.equals("slithering")) {
                    b = 37;
                } else {
                    b = -1;
                }
                break;
            case -1724158635:
                if (strReplace.equals("transition")) {
                    b = 55;
                } else {
                    b = -1;
                }
                break;
            case -1432726307:
                if (strReplace.equals("jogging")) {
                    b = 5;
                } else {
                    b = -1;
                }
                break;
            case -1360789100:
                if (strReplace.equals("chuyển")) {
                    b = 57;
                } else {
                    b = -1;
                }
                break;
            case -1262019409:
                if (strReplace.equals("bòthấp")) {
                    b = 39;
                } else {
                    b = -1;
                }
                break;
            case -1255142156:
                if (strReplace.equals("jumping")) {
                    b = 14;
                } else {
                    b = -1;
                }
                break;
            case -1130916716:
                if (strReplace.equals("chạybộ")) {
                    b = 7;
                } else {
                    b = -1;
                }
                break;
            case -1118597872:
                if (strReplace.equals("đangnhậndiện")) {
                    b = 60;
                } else {
                    b = -1;
                }
                break;
            case -1083815289:
                if (strReplace.equals("falling")) {
                    b = 31;
                } else {
                    b = -1;
                }
                break;
            case -1010009502:
                if (strReplace.equals("xuốngcầuthang")) {
                    b = 45;
                } else {
                    b = -1;
                }
                break;
            case -930743994:
                if (strReplace.equals("rising")) {
                    b = 47;
                } else {
                    b = -1;
                }
                break;
            case -907784338:
                if (strReplace.equals("sittingdown")) {
                    b = 53;
                } else {
                    b = -1;
                }
                break;
            case -802816482:
                if (strReplace.equals("ngồixuống")) {
                    b = 54;
                } else {
                    b = -1;
                }
                break;
            case -684708661:
                if (strReplace.equals("dangnhandien")) {
                    b = 61;
                } else {
                    b = -1;
                }
                break;
            case -474480429:
                if (strReplace.equals("bòtrườn")) {
                    b = 35;
                } else {
                    b = -1;
                }
                break;
            case -232388189:
                if (strReplace.equals("nằmxuống")) {
                    b = 50;
                } else {
                    b = -1;
                }
                break;
            case -220029554:
                if (strReplace.equals("upstair")) {
                    b = 40;
                } else {
                    b = -1;
                }
                break;
            case -22386832:
                if (strReplace.equals("đikhomlưng")) {
                    b = 12;
                } else {
                    b = -1;
                }
                break;
            case 105410:
                if (strReplace.equals("jog")) {
                    b = 4;
                } else {
                    b = -1;
                }
                break;
            case 107144:
                if (strReplace.equals("lie")) {
                    b = 27;
                } else {
                    b = -1;
                }
                break;
            case 109130:
                if (!strReplace.equals("ngã")) {
                    b = -1;
                }
                break;
            case 113291:
                if (strReplace.equals("run")) {
                    b = 2;
                } else {
                    b = -1;
                }
                break;
            case 113886:
                if (strReplace.equals("sit")) {
                    b = 24;
                } else {
                    b = -1;
                }
                break;
            case 349386:
                if (strReplace.equals("nằm")) {
                    b = 29;
                } else {
                    b = -1;
                }
                break;
            case 3135355:
                if (strReplace.equals("fall")) {
                    b = 30;
                } else {
                    b = -1;
                }
                break;
            case 3273774:
                if (strReplace.equals("jump")) {
                    b = 13;
                } else {
                    b = -1;
                }
                break;
            case 3292445:
                if (strReplace.equals("chạy")) {
                    b = 6;
                } else {
                    b = -1;
                }
                break;
            case 3500745:
                if (strReplace.equals("rise")) {
                    b = 46;
                } else {
                    b = -1;
                }
                break;
            case 3620208:
                if (strReplace.equals("nhảy")) {
                    b = 15;
                } else {
                    b = -1;
                }
                break;
            case 3620719:
                if (strReplace.equals("ngồi")) {
                    b = 26;
                } else {
                    b = -1;
                }
                break;
            case 3641801:
                if (strReplace.equals("walk")) {
                    b = 0;
                } else {
                    b = -1;
                }
                break;
            case 15740849:
                if (strReplace.equals("đứng")) {
                    b = 23;
                } else {
                    b = -1;
                }
                break;
            case 94750389:
                if (strReplace.equals("climb")) {
                    b = 16;
                } else {
                    b = -1;
                }
                break;
            case 94921767:
                if (strReplace.equals("crawl")) {
                    b = 33;
                } else {
                    b = -1;
                }
                break;
            case 103449397:
                if (strReplace.equals("lying")) {
                    b = 28;
                } else {
                    b = -1;
                }
                break;
            case 109757398:
                if (strReplace.equals("stand")) {
                    b = 21;
                } else {
                    b = -1;
                }
                break;
            case 109770895:
                if (strReplace.equals("stoop")) {
                    b = 9;
                } else {
                    b = -1;
                }
                break;
            case 441124183:
                if (strReplace.equals("lyingdown")) {
                    b = 49;
                } else {
                    b = -1;
                }
                break;
            case 784536959:
                if (strReplace.equals("đứngdậy")) {
                    b = 52;
                } else {
                    b = -1;
                }
                break;
            case 887206568:
                if (strReplace.equals("dangchuyen")) {
                    b = 58;
                } else {
                    b = -1;
                }
                break;
            case 915429645:
                if (strReplace.equals("climbing")) {
                    b = 17;
                } else {
                    b = -1;
                }
                break;
            case 940931136:
                if (strReplace.equals("transitional")) {
                    b = 56;
                } else {
                    b = -1;
                }
                break;
            case 1118815609:
                if (strReplace.equals("walking")) {
                    b = 1;
                } else {
                    b = -1;
                }
                break;
            case 1215662437:
                if (strReplace.equals("lêncầuthang")) {
                    b = 42;
                } else {
                    b = -1;
                }
                break;
            case 1250349565:
                if (strReplace.equals("đangchuyển")) {
                    b = 59;
                } else {
                    b = -1;
                }
                break;
            case 1312635980:
                if (strReplace.equals("standing")) {
                    b = 22;
                } else {
                    b = -1;
                }
                break;
            case 1319318503:
                if (strReplace.equals("downstair")) {
                    b = 43;
                } else {
                    b = -1;
                }
                break;
            case 1449401446:
                if (strReplace.equals("walkstoop")) {
                    b = 8;
                } else {
                    b = -1;
                }
                break;
            case 1471928039:
                if (strReplace.equals("bậtdậy")) {
                    b = 48;
                } else {
                    b = -1;
                }
                break;
            case 1550783935:
                if (strReplace.equals("running")) {
                    b = 3;
                } else {
                    b = -1;
                }
                break;
            case 1700256402:
                if (strReplace.equals("bentwalk")) {
                    b = 11;
                } else {
                    b = -1;
                }
                break;
            case 1725984347:
                if (strReplace.equals("crawling")) {
                    b = 34;
                } else {
                    b = -1;
                }
                break;
            case 1769018533:
                if (strReplace.equals("upstairs")) {
                    b = 41;
                } else {
                    b = -1;
                }
                break;
            case 1789254672:
                if (strReplace.equals("bentwalking")) {
                    b = 10;
                } else {
                    b = -1;
                }
                break;
            case 1911839535:
                if (strReplace.equals("ladderclimbing")) {
                    b = 18;
                } else {
                    b = -1;
                }
                break;
            case 1976672912:
                if (strReplace.equals("leothang")) {
                    b = 20;
                } else {
                    b = -1;
                }
                break;
            case 2100457676:
                if (strReplace.equals("sitting")) {
                    b = 25;
                } else {
                    b = -1;
                }
                break;
            default:
                b = -1;
                break;
        }
        switch (b) {
            case 0:
            case 1:
                return "Walking";
            case 2:
            case 3:
                return "Running";
            case 4:
            case 5:
            case 6:
            case 7:
                return "Jogging";
            case 8:
            case 9:
            case 10:
            case 11:
            case 12:
                return "WalkStoop";
            case 13:
            case 14:
            case 15:
                return "Jumping";
            case 16:
            case 17:
            case 18:
            case 19:
            case 20:
                return "Climbing";
            case 21:
            case 22:
            case 23:
                return "Standing";
            case 24:
            case 25:
            case 26:
                return "Sitting";
            case 27:
            case 28:
            case 29:
                return LYING;
            case 30:
            case 31:
            case 32:
                return FALLING;
            case 33:
            case 34:
            case 35:
                return "Crawling";
            case 36:
            case 37:
            case 38:
            case 39:
                return "Slithering";
            case 40:
            case 41:
            case 42:
                return "UpStair";
            case 43:
            case 44:
            case 45:
                return "DownStair";
            case 46:
            case 47:
            case 48:
                return "Rising";
            case 49:
            case 50:
                return "LyingDown";
            case 51:
            case 52:
                return "StandUp";
            case 53:
            case 54:
                return "SittingDown";
            case 55:
            case 56:
            case 57:
            case 58:
            case 59:
            case 60:
            case 61:
                return TRANSITION;
            default:
                for (ActivityPresentation.Item item : ActivityPresentation.activities()) {
                    if (item.label.equalsIgnoreCase(strReplace) || item.label.toLowerCase(Locale.ROOT).replace(" ", "").equals(strReplace)) {
                        return item.label;
                    }
                }
                return "";
        }
    }

    private RecognitionResult result(String str, float f, String str2, float f2, long j, RecognitionResult.Reason reason) {
        this.last = new RecognitionResult(str, f, str2, f2, j, reason);
        return this.last;
    }

    public void reset() {
        this.stable = TRANSITION;
        this.fallStartedAt = -1L;
        this.lastAt = -1L;
        this.activity.clear();
        this.fall.clear();
        this.last = RecognitionResult.waiting();
    }

    public RecognitionResult update(String str, float f, long j) {
        return accept(str, f, j, false);
    }

    public RecognitionResult updateConfirmed(String str, float f, long j) {
        if (j < 0 || (this.lastAt >= 0 && j < this.lastAt)) {
            return this.last;
        }
        String strNormalize = normalize(str);
        if (strNormalize.isEmpty()) {
            return this.last;
        }
        this.lastAt = j;
        float f2 = RecognitionResult.validPercent(f) ? f : -1.0f;
        this.activity.clear();
        this.fall.clear();
        if (!FALLING.equals(strNormalize)) {
            if (TRANSITION.equals(strNormalize)) {
                this.stable = TRANSITION;
                this.fallStartedAt = -1L;
                return result(TRANSITION, -1.0f, strNormalize, f2, j, RecognitionResult.Reason.CONFIRMING);
            }
            this.stable = strNormalize;
            this.fallStartedAt = -1L;
            return result(strNormalize, f2, strNormalize, f2, j, RecognitionResult.Reason.STABLE);
        }
        if (f2 >= 0.0f) {
            if (!FALLING.equals(this.stable)) {
                this.fallStartedAt = j;
            }
            this.stable = FALLING;
            return result(FALLING, f2, strNormalize, f2, j, f2 < 0.0f ? RecognitionResult.Reason.FALL_HELD : RecognitionResult.Reason.STABLE);
        }
        if (FALLING.equals(this.stable) && this.fallStartedAt >= 0 && j - this.fallStartedAt < MIN_FALL_HOLD_MS) {
            return result(FALLING, -1.0f, strNormalize, f2, j, RecognitionResult.Reason.FALL_HELD);
        }
        this.stable = TRANSITION;
        this.fallStartedAt = -1L;
        return result(TRANSITION, -1.0f, strNormalize, f2, j, RecognitionResult.Reason.UNCERTAIN);
    }

    public RecognitionResult updateWithoutConfidence(String str, long j) {
        return accept(str, -1.0f, j, true);
    }
}
