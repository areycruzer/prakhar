package org.prakhar.field.qa.sports;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.util.concurrent.atomic.AtomicReference;

public class SportSmoke extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        String[][] fixtures = new String[][] {
            {"badminton","ON-TIME RETURNS","8 / 10"},
            {"athletics","LATEST LAP GAP","4 s"},
            {"cricket","BALLS ON TARGET","8 / 12"},
            {"football","CONTROLLED ESCAPES","7 / 10"},
            {"hockey","CONTROLLED ENTRIES","2 / 3"},
            {"swimming","MEAN LENGTH TIME","18.9 s"},
            {"volleyball","USABLE FIRST PASSES","2 / 4"},
            {"gymnastics","UNINTERRUPTED TRANSITIONS","3 / 4"},
            {"table-tennis","IN-ZONE RETURNS","2 / 4"},
            {"basketball","OFFENSIVE REBOUNDS","2 / 4"},
            {"kabaddi","SCORING RAIDS","2 / 4"},
            {"handball","BREAKS WITH A SHOT","2 / 4"},
            {"wrestling","RECONCILED BOUTS","1 / 2"},
            {"boxing","ROUNDS COMPLETED","2 / 3"},
            {"judo","VERIFIED MATCHES","2 / 3"},
            {"archery","PUBLISHED RESULTS","2 / 3"}
        };
        Bundle result = new Bundle();
        StringBuilder lines = new StringBuilder("\n");
        try {
            for (String[] fixture : fixtures) {
                Intent launch = new Intent();
                launch.setClassName("org.prakhar.field", "org.prakhar.field.sports.SportsActivity");
                launch.putExtra("sport_id", fixture[0]);
                launch.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                Activity screen = startActivitySync(launch);
                requireAndTap(screen, "Open fictional example");
                waitForIdleSync();
                require(screen, "FICTIONAL EXAMPLE");
                require(screen, fixture[1]);
                require(screen, fixture[2]);
                lines.append("PASS ").append(fixture[0]).append(" ").append(fixture[2]).append("\n");
                runOnMainSync(screen::finish);
                waitForIdleSync();
            }
            result.putString("stream", lines.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            lines.append(error.getClass().getSimpleName()).append(": ").append(error.getMessage());
            result.putString("stream", lines.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void requireAndTap(Activity activity, String text) {
        require(activity, text);
        runOnMainSync(() -> search(activity.getWindow().getDecorView(), text).performClick());
    }

    private void require(Activity activity, String text) {
        AtomicReference<View> found = new AtomicReference<>();
        runOnMainSync(() -> found.set(search(activity.getWindow().getDecorView(), text)));
        if (found.get() == null || !found.get().isShown()) throw new AssertionError("Missing " + text);
    }

    private View search(View current, String text) {
        if (current instanceof TextView && text.contentEquals(((TextView) current).getText())) return current;
        if (current instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) current;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View found = search(parent.getChildAt(i), text);
                if (found != null) return found;
            }
        }
        return null;
    }
}
