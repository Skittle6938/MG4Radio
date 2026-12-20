.class Lcom/saicmotor/radio/manager/RadioStationManager$3;
.super Landroid/os/AsyncTask;
.source "RadioStationManager.java"


# annotations
.annotation system Ldalvik/annotation/EnclosingMethod;
    value = Lcom/saicmotor/radio/manager/RadioStationManager;->seek(Z)V
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x0
    name = null
.end annotation

.annotation system Ldalvik/annotation/Signature;
    value = {
        "Landroid/os/AsyncTask<",
        "Ljava/lang/Void;",
        "Ljava/lang/Void;",
        "Ljava/lang/Void;",
        ">;"
    }
.end annotation


# instance fields
.field final synthetic this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

.field final synthetic val$isForward:Z


# direct methods
.method constructor <init>(Lcom/saicmotor/radio/manager/RadioStationManager;Z)V
    .locals 0

    .line 360
    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager$3;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    iput-boolean p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager$3;->val$isForward:Z

    invoke-direct {p0}, Landroid/os/AsyncTask;-><init>()V

    return-void
.end method


# virtual methods
.method protected bridge synthetic doInBackground([Ljava/lang/Object;)Ljava/lang/Object;
    .locals 0

    .line 360
    check-cast p1, [Ljava/lang/Void;

    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager$3;->doInBackground([Ljava/lang/Void;)Ljava/lang/Void;

    move-result-object p1

    return-object p1
.end method

.method protected varargs doInBackground([Ljava/lang/Void;)Ljava/lang/Void;
    .locals 4

    .line 363
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager$3;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {p1}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object p1

    monitor-enter p1

    .line 367
    :try_start_0
    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$3;->val$isForward:Z

    const/4 v1, 0x0

    if-eqz v0, :cond_0

    .line 368
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$3;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {v0}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object v0

    invoke-virtual {v0, v1, v1}, Landroid/hardware/radio/RadioTuner;->seek(IZ)I

    move-result v0

    goto :goto_0

    .line 370
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$3;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {v0}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object v0

    const/4 v2, 0x1

    invoke-virtual {v0, v2, v1}, Landroid/hardware/radio/RadioTuner;->seek(IZ)I

    move-result v0

    .line 372
    :goto_0
    invoke-static {}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v1

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "seek ret = "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v2, v0}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {v1, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V
    :try_end_0
    .catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    goto :goto_1

    :catchall_0
    move-exception v0

    goto :goto_2

    :catch_0
    move-exception v0

    .line 375
    :try_start_1
    invoke-virtual {v0}, Ljava/lang/Exception;->printStackTrace()V

    .line 377
    :goto_1
    monitor-exit p1

    const/4 p1, 0x0

    return-object p1

    :goto_2
    monitor-exit p1
    :try_end_1
    .catchall {:try_start_1 .. :try_end_1} :catchall_0

    throw v0
.end method

.method protected bridge synthetic onPostExecute(Ljava/lang/Object;)V
    .locals 0

    .line 360
    check-cast p1, Ljava/lang/Void;

    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager$3;->onPostExecute(Ljava/lang/Void;)V

    return-void
.end method

.method protected onPostExecute(Ljava/lang/Void;)V
    .locals 0

    # MG4Radio : onTunerSearchStarted() est appelé dans RadioStationManager.seek() avant l'AsyncTask pour éviter de ré-armer msg 4 après un callback HAL rapide (issues #30, #33).
    return-void
.end method
