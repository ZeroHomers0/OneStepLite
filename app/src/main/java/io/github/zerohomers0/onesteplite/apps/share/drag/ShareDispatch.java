package io.github.zerohomers0.onesteplite;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

/** Cross-process delivery. The drag session retains ownership of the read grant. */
final class ShareDispatch {
    private ShareDispatch() {}

    static String prepare(Context context, ComponentName target, Intent intent,
            IBinder receipt, DropPermissionContract grant) {
        Bundle data = new Bundle();
        data.putParcelable("intent", intent);
        data.putBinder("receipt", receipt);
        data.putString("operation", ShareActions.operation(target));
        if (grant != null) data.putBinder("grant", grant.token);
        Bundle reply = context.getContentResolver().call(ContentInboxProvider.ROOT,
                grant == null ? "prepare_share" : "prepare_external", null, data);
        String capability = reply == null ? null : reply.getString("token");
        if (capability == null) throw new IllegalStateException("Missing delivery capability");
        return capability;
    }

    static void launch(Context context, String capability) {
        context.startActivity(new Intent().setComponent(new ComponentName(ContentInboxProvider.MODULE,
                ContentImportActivity.class.getName())).putExtra("launch_token", capability)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                        | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
    }
}
