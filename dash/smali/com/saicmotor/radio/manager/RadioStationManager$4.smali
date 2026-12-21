.class Lcom/saicmotor/radio/manager/RadioStationManager$4;
.super Landroid/os/AsyncTask;
.source "RadioStationManager.java"


# annotations
.annotation system Ldalvik/annotation/EnclosingMethod;
    value = Lcom/saicmotor/radio/manager/RadioStationManager;->scan(I)V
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

.field final synthetic val$radioBand:I


# direct methods
.method constructor <init>(Lcom/saicmotor/radio/manager/RadioStationManager;I)V
    .locals 0

    .line 444
    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    iput p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->val$radioBand:I

    invoke-direct {p0}, Landroid/os/AsyncTask;-><init>()V

    return-void
.end method


# virtual methods
.method protected bridge synthetic doInBackground([Ljava/lang/Object;)Ljava/lang/Object;
    .locals 0

    .line 444
    check-cast p1, [Ljava/lang/Void;

    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager$4;->doInBackground([Ljava/lang/Void;)Ljava/lang/Void;

    move-result-object p1

    return-object p1
.end method

.method protected varargs doInBackground([Ljava/lang/Void;)Ljava/lang/Void;
    .locals 4

    .line 447
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {p1}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object p1

    monitor-enter p1

    .line 449
    :try_start_0
    iget v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->val$radioBand:I

    const/4 v1, 0x1

    if-nez v0, :cond_0

    # MG4Radio : séquence identique à SWI68 RadioTunerExt.scan(1, true) : setConfiguration(mAmConfig), cancel(), scan(0, false).
    const/4 v2, 0x0

    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-virtual {v0, v2}, Lcom/saicmotor/radio/manager/RadioStationManager;->getRadioConfig(I)Landroid/hardware/radio/RadioManager$BandConfig;

    move-result-object v3

    if-eqz v3, :cond_am_no_cfg

    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {v0}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object v0

    invoke-virtual {v0, v3}, Landroid/hardware/radio/RadioTuner;->setConfiguration(Landroid/hardware/radio/RadioManager$BandConfig;)I

    :cond_am_no_cfg
    .line 450
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {v0}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object v0

    invoke-virtual {v0}, Landroid/hardware/radio/RadioTuner;->cancel()I

    invoke-virtual {v0, v2, v2}, Landroid/hardware/radio/RadioTuner;->scan(IZ)I

    move-result v0

    invoke-static {v0}, Lapp/mg4dash/radiodash/RadioDash;->logAmScanStart(I)V

    .line 451
    invoke-static {}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v1

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "scan ret -> "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v2, v0}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {v1, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    goto :goto_0

    .line 452
    :cond_0
    iget v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->val$radioBand:I

    if-ne v0, v1, :cond_1

    .line 453
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager$4;->this$0:Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-static {v0}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;

    move-result-object v0

    invoke-virtual {v0}, Landroid/hardware/radio/RadioTuner;->startBackgroundScan()Z

    move-result v0

    .line 454
    invoke-static {}, Lcom/saicmotor/radio/manager/RadioStationManager;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v1

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "scan ret -> "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v2, v0}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {v1, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 457
    :cond_1
    :goto_0
    monitor-exit p1

    const/4 p1, 0x0

    return-object p1

    :catchall_0
    move-exception v0

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v0
.end method

.method protected bridge synthetic onPostExecute(Ljava/lang/Object;)V
    .locals 0

    .line 444
    check-cast p1, Ljava/lang/Void;

    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager$4;->onPostExecute(Ljava/lang/Void;)V

    return-void
.end method

.method protected onPostExecute(Ljava/lang/Void;)V
    .locals 0

    # MG4Radio : onTunerScanStarted() est appelé dans RadioStationManager.scan(0) avant l'AsyncTask pour éviter la course avec le HAL.
    return-void
.end method
