.class public Lcom/saicmotor/radio/manager/RadioStationManager;
.super Ljava/lang/Object;
.source "RadioStationManager.java"


# annotations
.annotation system Ldalvik/annotation/MemberClasses;
    value = {
        Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;
    }
.end annotation


# static fields
.field private static final LOG:Lcom/saicmotor/radio/utils/log/Logger;

.field private static lock:Ljava/lang/Object;

.field private static mRadioStationManager:Lcom/saicmotor/radio/manager/RadioStationManager;


# instance fields
.field private mAmConfig:Landroid/hardware/radio/RadioManager$AmBandConfig;

.field private mAmDescriptor:Landroid/hardware/radio/RadioManager$AmBandDescriptor;

.field private final mCancelFinished:Ljava/lang/Object;

.field private mContext:Landroid/content/Context;

.field private mFmConfig:Landroid/hardware/radio/RadioManager$FmBandConfig;

.field private mFmDescriptor:Landroid/hardware/radio/RadioManager$FmBandDescriptor;

.field private mHandler:Landroid/os/Handler;

.field private final mModules:Ljava/util/List;
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "Ljava/util/List<",
            "Landroid/hardware/radio/RadioManager$ModuleProperties;",
            ">;"
        }
    .end annotation
.end field

.field private mRadioManager:Landroid/hardware/radio/RadioManager;

.field private mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

.field private mRadioTuner:Landroid/hardware/radio/RadioTuner;

.field private mRadioTunerOpenLock:Ljava/lang/Object;

.field private mScanning:Z

.field private mSearching:Z


# direct methods
.method static constructor <clinit>()V
    .locals 2

    .line 33
    new-instance v0, Lcom/saicmotor/radio/utils/log/Logger;

    const-class v1, Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-direct {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;-><init>(Ljava/lang/Class;)V

    sput-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    .line 54
    new-instance v0, Ljava/lang/Object;

    invoke-direct {v0}, Ljava/lang/Object;-><init>()V

    sput-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->lock:Ljava/lang/Object;

    return-void
.end method

.method public constructor <init>()V
    .locals 2

    .line 32
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    .line 42
    new-instance v0, Ljava/util/ArrayList;

    invoke-direct {v0}, Ljava/util/ArrayList;-><init>()V

    iput-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    .line 46
    new-instance v0, Ljava/lang/Object;

    invoke-direct {v0}, Ljava/lang/Object;-><init>()V

    iput-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mCancelFinished:Ljava/lang/Object;

    .line 47
    new-instance v0, Ljava/lang/Object;

    invoke-direct {v0}, Ljava/lang/Object;-><init>()V

    iput-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTunerOpenLock:Ljava/lang/Object;

    const/4 v0, 0x0

    .line 49
    iput-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    .line 50
    iput-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    .line 270
    new-instance v0, Landroid/os/Handler;

    new-instance v1, Lcom/saicmotor/radio/manager/RadioStationManager$2;

    invoke-direct {v1, p0}, Lcom/saicmotor/radio/manager/RadioStationManager$2;-><init>(Lcom/saicmotor/radio/manager/RadioStationManager;)V

    invoke-direct {v0, v1}, Landroid/os/Handler;-><init>(Landroid/os/Handler$Callback;)V

    iput-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mHandler:Landroid/os/Handler;

    return-void
.end method

.method static synthetic access$000()Lcom/saicmotor/radio/utils/log/Logger;
    .locals 1

    .line 32
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    return-object v0
.end method

.method static synthetic access$100(Lcom/saicmotor/radio/manager/RadioStationManager;)Ljava/lang/Object;
    .locals 0

    .line 32
    iget-object p0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mCancelFinished:Ljava/lang/Object;

    return-object p0
.end method

.method static synthetic access$200(Lcom/saicmotor/radio/manager/RadioStationManager;)Landroid/hardware/radio/RadioTuner;
    .locals 0

    .line 32
    iget-object p0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    return-object p0
.end method

.method static synthetic access$300(Lcom/saicmotor/radio/manager/RadioStationManager;)Z
    .locals 0

    .line 32
    iget-boolean p0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    return p0
.end method

.method static synthetic access$400(Lcom/saicmotor/radio/manager/RadioStationManager;)Z
    .locals 0

    .line 32
    iget-boolean p0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    return p0
.end method

.method static synthetic access$500(Lcom/saicmotor/radio/manager/RadioStationManager;)Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;
    .locals 0

    .line 32
    iget-object p0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    return-object p0
.end method

.method public static getInstance()Lcom/saicmotor/radio/manager/RadioStationManager;
    .locals 2

    .line 57
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManager:Lcom/saicmotor/radio/manager/RadioStationManager;

    if-nez v0, :cond_0

    .line 58
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->lock:Ljava/lang/Object;

    monitor-enter v0

    .line 59
    :try_start_0
    new-instance v1, Lcom/saicmotor/radio/manager/RadioStationManager;

    invoke-direct {v1}, Lcom/saicmotor/radio/manager/RadioStationManager;-><init>()V

    sput-object v1, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManager:Lcom/saicmotor/radio/manager/RadioStationManager;

    .line 60
    monitor-exit v0

    goto :goto_0

    :catchall_0
    move-exception v1

    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v1

    .line 62
    :cond_0
    :goto_0
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManager:Lcom/saicmotor/radio/manager/RadioStationManager;

    return-object v0
.end method


# virtual methods
.method public cancel()V
    .locals 3

    .line 420
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "cancel"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 421
    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    if-nez v0, :cond_0

    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    if-eqz v0, :cond_1

    .line 422
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_1

    .line 423
    monitor-enter v0

    .line 424
    :try_start_0
    sget-object v1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v2, "do cancel -> stop"

    invoke-virtual {v1, v2}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 425
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v1}, Landroid/hardware/radio/RadioTuner;->stop()V

    .line 426
    monitor-exit v0

    goto :goto_0

    :catchall_0
    move-exception v1

    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v1

    :cond_1
    :goto_0
    return-void
.end method

.method public cancelAnnouncement()V
    .locals 1

    .line 589
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    .line 590
    invoke-virtual {v0}, Landroid/hardware/radio/RadioTuner;->cancelAnnouncement()V

    :cond_0
    return-void
.end method

.method public checkStatusNormal()Z
    .locals 1

    .line 346
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    if-nez v0, :cond_0

    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    if-nez v0, :cond_0

    const/4 v0, 0x1

    goto :goto_0

    :cond_0
    const/4 v0, 0x0

    :goto_0
    return v0
.end method

.method public checkStatusSearchAndScan()Z
    .locals 1

    .line 351
    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    if-nez v0, :cond_1

    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    if-eqz v0, :cond_0

    goto :goto_0

    :cond_0
    const/4 v0, 0x0

    goto :goto_1

    :cond_1
    :goto_0
    const/4 v0, 0x1

    :goto_1
    return v0
.end method

.method public closeRadio()V
    .locals 2

    .line 184
    new-instance v0, Lcom/saicmotor/radio/manager/RadioStationManager$1;

    invoke-direct {v0, p0}, Lcom/saicmotor/radio/manager/RadioStationManager$1;-><init>(Lcom/saicmotor/radio/manager/RadioStationManager;)V

    const/4 v1, 0x0

    new-array v1, v1, [Ljava/lang/Void;

    .line 219
    invoke-virtual {v0, v1}, Landroid/os/AsyncTask;->execute([Ljava/lang/Object;)Landroid/os/AsyncTask;

    return-void
.end method

.method public closeRadioTuner()V
    .locals 2

    .line 223
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "closeRadioTuner"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 224
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    .line 225
    monitor-enter v0

    .line 226
    :try_start_0
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v1}, Landroid/hardware/radio/RadioTuner;->close()V

    const/4 v1, 0x0

    .line 227
    iput-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    .line 228
    monitor-exit v0

    goto :goto_0

    :catchall_0
    move-exception v1

    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v1

    :cond_0
    :goto_0
    return-void
.end method

.method public closeTunerFmAm()V
    .locals 2

    .line 335
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    .line 336
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "closeTunerFmAm(): start to close()"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 337
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Landroid/hardware/radio/RadioTuner;->setMute(Z)I

    goto :goto_0

    .line 341
    :cond_0
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "closeTunerFmAm(): already closed."

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    :goto_0
    return-void
.end method

.method public getRadioConfig(I)Landroid/hardware/radio/RadioManager$BandConfig;
    .locals 2

    .line 129
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "getRadioConfig()"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    if-eqz p1, :cond_1

    const/4 v0, 0x1

    if-eq p1, v0, :cond_0

    const/4 p1, 0x0

    return-object p1

    .line 135
    :cond_0
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mFmConfig:Landroid/hardware/radio/RadioManager$FmBandConfig;

    return-object p1

    .line 133
    :cond_1
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mAmConfig:Landroid/hardware/radio/RadioManager$AmBandConfig;

    return-object p1
.end method

.method public getRadioTuner()Landroid/hardware/radio/RadioTuner;
    .locals 1

    .line 170
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    return-object v0
.end method

.method public getScanStatus()Z
    .locals 1

    .line 162
    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    return v0
.end method

.method public getSearchStatus()Z
    .locals 1

    .line 166
    iget-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    return v0
.end method

.method public getpara(II)V
    .locals 0

    .line 509
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p1, :cond_0

    .line 510
    monitor-enter p1

    .line 512
    :try_start_0
    monitor-exit p1

    goto :goto_0

    :catchall_0
    move-exception p2

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p2

    :cond_0
    :goto_0
    return-void
.end method

.method public hasDualTuners()Z
    .locals 2

    .line 505
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    invoke-interface {v0}, Ljava/util/List;->size()I

    move-result v0

    const/4 v1, 0x2

    if-lt v0, v1, :cond_0

    const/4 v0, 0x1

    goto :goto_0

    :cond_0
    const/4 v0, 0x0

    :goto_0
    return v0
.end method

.method public initialize(Landroid/content/Context;Landroid/hardware/radio/RadioTuner$Callback;)V
    .locals 8

    .line 74
    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    const-string v0, "broadcastradio"

    .line 75
    invoke-virtual {p1, v0}, Landroid/content/Context;->getSystemService(Ljava/lang/String;)Ljava/lang/Object;

    move-result-object p1

    check-cast p1, Landroid/hardware/radio/RadioManager;

    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioManager:Landroid/hardware/radio/RadioManager;

    .line 76
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v0, "initialize()"

    invoke-virtual {p1, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 77
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioManager:Landroid/hardware/radio/RadioManager;

    if-nez p1, :cond_0

    .line 78
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string p2, "RadioManager could not be loaded."

    invoke-virtual {p1, p2}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    return-void

    .line 81
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    invoke-virtual {p1, v0}, Landroid/hardware/radio/RadioManager;->listModules(Ljava/util/List;)I

    move-result p1

    if-eqz p1, :cond_1

    .line 83
    sget-object p2, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "Load modules failed with status: "

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object p1

    invoke-virtual {p2, p1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    return-void

    .line 86
    :cond_1
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "initialize(); listModules complete: "

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/Object;)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {p1, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 87
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    invoke-interface {p1}, Ljava/util/List;->size()I

    move-result p1

    if-nez p1, :cond_2

    .line 88
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string p2, "No radio modules on device."

    invoke-virtual {p1, p2}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    return-void

    .line 93
    :cond_2
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    const/4 v0, 0x0

    invoke-interface {p1, v0}, Ljava/util/List;->get(I)Ljava/lang/Object;

    move-result-object p1

    check-cast p1, Landroid/hardware/radio/RadioManager$ModuleProperties;

    invoke-virtual {p1}, Landroid/hardware/radio/RadioManager$ModuleProperties;->getBands()[Landroid/hardware/radio/RadioManager$BandDescriptor;

    move-result-object p1

    array-length v1, p1

    move v2, v0

    :goto_0
    const/4 v3, 0x1

    if-ge v2, v1, :cond_5

    aget-object v4, p1, v2

    .line 94
    sget-object v5, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v6, Ljava/lang/StringBuilder;

    invoke-direct {v6}, Ljava/lang/StringBuilder;-><init>()V

    const-string v7, "loading band: "

    invoke-virtual {v6, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v4}, Landroid/hardware/radio/RadioManager$BandDescriptor;->toString()Ljava/lang/String;

    move-result-object v7

    invoke-virtual {v6, v7}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v6}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v6

    invoke-virtual {v5, v6}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 96
    iget-object v5, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mFmDescriptor:Landroid/hardware/radio/RadioManager$FmBandDescriptor;

    if-nez v5, :cond_3

    invoke-virtual {v4}, Landroid/hardware/radio/RadioManager$BandDescriptor;->getType()I

    move-result v5

    if-ne v5, v3, :cond_3

    .line 97
    move-object v3, v4

    check-cast v3, Landroid/hardware/radio/RadioManager$FmBandDescriptor;

    iput-object v3, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mFmDescriptor:Landroid/hardware/radio/RadioManager$FmBandDescriptor;

    .line 100
    :cond_3
    iget-object v3, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mAmDescriptor:Landroid/hardware/radio/RadioManager$AmBandDescriptor;

    if-nez v3, :cond_4

    invoke-virtual {v4}, Landroid/hardware/radio/RadioManager$BandDescriptor;->getType()I

    move-result v3

    if-nez v3, :cond_4

    .line 101
    check-cast v4, Landroid/hardware/radio/RadioManager$AmBandDescriptor;

    iput-object v4, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mAmDescriptor:Landroid/hardware/radio/RadioManager$AmBandDescriptor;

    :cond_4
    add-int/lit8 v2, v2, 0x1

    goto :goto_0

    .line 105
    :cond_5
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mFmDescriptor:Landroid/hardware/radio/RadioManager$FmBandDescriptor;

    if-nez p1, :cond_6

    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mAmDescriptor:Landroid/hardware/radio/RadioManager$AmBandDescriptor;

    if-nez p1, :cond_6

    .line 106
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string p2, "No AM and FM radio bands could be loaded."

    invoke-virtual {p1, p2}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    return-void

    .line 111
    :cond_6
    new-instance p1, Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;

    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mFmDescriptor:Landroid/hardware/radio/RadioManager$FmBandDescriptor;

    invoke-direct {p1, v1}, Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;-><init>(Landroid/hardware/radio/RadioManager$FmBandDescriptor;)V

    .line 112
    invoke-virtual {p1, v3}, Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;->setStereo(Z)Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;

    move-result-object p1

    .line 113
    invoke-virtual {p1, v3}, Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;->setRds(Z)Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;

    move-result-object p1

    .line 114
    invoke-virtual {p1}, Landroid/hardware/radio/RadioManager$FmBandConfig$Builder;->build()Landroid/hardware/radio/RadioManager$FmBandConfig;

    move-result-object p1

    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mFmConfig:Landroid/hardware/radio/RadioManager$FmBandConfig;

    .line 115
    new-instance p1, Landroid/hardware/radio/RadioManager$AmBandConfig$Builder;

    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mAmDescriptor:Landroid/hardware/radio/RadioManager$AmBandDescriptor;

    invoke-direct {p1, v1}, Landroid/hardware/radio/RadioManager$AmBandConfig$Builder;-><init>(Landroid/hardware/radio/RadioManager$AmBandDescriptor;)V

    .line 116
    invoke-virtual {p1, v3}, Landroid/hardware/radio/RadioManager$AmBandConfig$Builder;->setStereo(Z)Landroid/hardware/radio/RadioManager$AmBandConfig$Builder;

    move-result-object p1

    .line 117
    invoke-virtual {p1}, Landroid/hardware/radio/RadioManager$AmBandConfig$Builder;->build()Landroid/hardware/radio/RadioManager$AmBandConfig;

    move-result-object p1

    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mAmConfig:Landroid/hardware/radio/RadioManager$AmBandConfig;

    .line 119
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioManager:Landroid/hardware/radio/RadioManager;

    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mModules:Ljava/util/List;

    invoke-interface {p1, v0}, Ljava/util/List;->get(I)Ljava/lang/Object;

    move-result-object p1

    check-cast p1, Landroid/hardware/radio/RadioManager$ModuleProperties;

    invoke-virtual {p1}, Landroid/hardware/radio/RadioManager$ModuleProperties;->getId()I

    move-result v2

    const/4 v3, 0x0

    const/4 v4, 0x1

    const/4 v6, 0x0

    move-object v5, p2

    invoke-virtual/range {v1 .. v6}, Landroid/hardware/radio/RadioManager;->openTuner(ILandroid/hardware/radio/RadioManager$BandConfig;ZLandroid/hardware/radio/RadioTuner$Callback;Landroid/os/Handler;)Landroid/hardware/radio/RadioTuner;

    move-result-object p1

    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    .line 121
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-static {p1}, Lcom/saicmotor/radio/utils/RadioSharedPreference;->getInstance(Landroid/content/Context;)Lcom/saicmotor/radio/utils/RadioSharedPreference;

    move-result-object p1

    invoke-virtual {p1}, Lcom/saicmotor/radio/utils/RadioSharedPreference;->getRdsInfo()I

    move-result p1

    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager;->setRdsConfig(I)V

    return-void
.end method

.method public isMuted()Z
    .locals 4

    .line 492
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "isMuted"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 493
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    .line 494
    monitor-enter v0

    .line 495
    :try_start_0
    sget-object v1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "isMuted mRadioTuner.getMute() = "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    iget-object v3, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v3}, Landroid/hardware/radio/RadioTuner;->getMute()Z

    move-result v3

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v2

    invoke-virtual {v1, v2}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 496
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v1}, Landroid/hardware/radio/RadioTuner;->getMute()Z

    move-result v1

    monitor-exit v0

    return v1

    :catchall_0
    move-exception v1

    .line 497
    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v1

    .line 499
    :cond_0
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "isMuted()  mRadioTuner = null"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    const/4 v0, 0x1

    return v0
.end method

.method public mute(Z)Z
    .locals 3

    .line 477
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "mute"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 478
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    .line 479
    monitor-enter v0

    .line 480
    :try_start_0
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v1, p1}, Landroid/hardware/radio/RadioTuner;->setMute(Z)I

    .line 481
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "mute mRadioTuner.getMute() = "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    iget-object v2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v2}, Landroid/hardware/radio/RadioTuner;->getMute()Z

    move-result v2

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {p1, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 485
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {p1}, Landroid/hardware/radio/RadioTuner;->getMute()Z

    move-result p1

    monitor-exit v0

    return p1

    :catchall_0
    move-exception p1

    .line 486
    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p1

    :cond_0
    const/4 p1, 0x0

    return p1
.end method

.method public openRadioBand(ILandroid/hardware/radio/RadioTuner$Callback;Landroid/hardware/radio/DabTuner$Callback;)I
    .locals 6

    const/high16 v0, -0x80000000

    const/4 v1, 0x1

    if-eqz p1, :cond_2

    if-eq p1, v1, :cond_2

    const/4 v2, 0x4

    if-eq p1, v2, :cond_0

    goto/16 :goto_1

    .line 306
    :cond_0
    sget-object v2, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v3, "openRadioBand  onOpenDab"

    invoke-virtual {v2, v3}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 310
    iget-object v2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-nez v2, :cond_1

    .line 311
    sget-object v2, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManager:Lcom/saicmotor/radio/manager/RadioStationManager;

    iget-object v3, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-virtual {v2, v3, p2}, Lcom/saicmotor/radio/manager/RadioStationManager;->initialize(Landroid/content/Context;Landroid/hardware/radio/RadioTuner$Callback;)V

    .line 315
    :cond_1
    iget-object p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    if-eqz p2, :cond_6

    .line 316
    invoke-interface {p2, p3}, Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;->onOpenDab(Landroid/hardware/radio/DabTuner$Callback;)I

    goto :goto_1

    .line 282
    :cond_2
    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager;->getRadioConfig(I)Landroid/hardware/radio/RadioManager$BandConfig;

    move-result-object p3

    if-nez p3, :cond_3

    .line 285
    sget-object p2, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance p3, Ljava/lang/StringBuilder;

    invoke-direct {p3}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "Cannot create config for radio band: "

    invoke-virtual {p3, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {p3, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {p3}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object p1

    invoke-virtual {p2, p1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    return v0

    .line 289
    :cond_3
    iget-object v2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTunerOpenLock:Ljava/lang/Object;

    monitor-enter v2

    .line 290
    :try_start_0
    iget-object v3, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v3, :cond_4

    .line 291
    sget-object p2, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v3, Ljava/lang/StringBuilder;

    invoke-direct {v3}, Ljava/lang/StringBuilder;-><init>()V

    const-string v4, " mRadioTuner.setConfiguration(config):"

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v3, p3}, Ljava/lang/StringBuilder;->append(Ljava/lang/Object;)Ljava/lang/StringBuilder;

    invoke-virtual {v3}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v3

    invoke-virtual {p2, v3}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 292
    iget-object p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {p2, p3}, Landroid/hardware/radio/RadioTuner;->setConfiguration(Landroid/hardware/radio/RadioManager$BandConfig;)I

    goto :goto_0

    .line 294
    :cond_4
    sget-object v3, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v4, Ljava/lang/StringBuilder;

    invoke-direct {v4}, Ljava/lang/StringBuilder;-><init>()V

    const-string v5, " mRadioManager.openTuner(config):"

    invoke-virtual {v4, v5}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v4, p3}, Ljava/lang/StringBuilder;->append(Ljava/lang/Object;)Ljava/lang/StringBuilder;

    invoke-virtual {v4}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v4

    invoke-virtual {v3, v4}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 295
    sget-object v3, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManager:Lcom/saicmotor/radio/manager/RadioStationManager;

    iget-object v4, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-virtual {v3, v4, p2}, Lcom/saicmotor/radio/manager/RadioStationManager;->initialize(Landroid/content/Context;Landroid/hardware/radio/RadioTuner$Callback;)V

    .line 298
    iget-object p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p2, :cond_5

    .line 299
    iget-object p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {p2, p3}, Landroid/hardware/radio/RadioTuner;->setConfiguration(Landroid/hardware/radio/RadioManager$BandConfig;)I

    .line 302
    :cond_5
    :goto_0
    monitor-exit v2
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    .line 323
    :cond_6
    :goto_1
    iget-object p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p2, :cond_8

    if-ne p1, v1, :cond_7

    .line 325
    invoke-virtual {p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager;->scan(I)V

    :cond_7
    const/4 p1, 0x0

    return p1

    .line 329
    :cond_8
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string p2, " mRadioTuner is null "

    invoke-virtual {p1, p2}, Lcom/saicmotor/radio/utils/log/Logger;->e(Ljava/lang/String;)V

    return v0

    :catchall_0
    move-exception p1

    .line 302
    :try_start_1
    monitor-exit v2
    :try_end_1
    .catchall {:try_start_1 .. :try_end_1} :catchall_0

    throw p1
.end method

.method public resetpara(II)V
    .locals 0

    .line 526
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p1, :cond_0

    .line 527
    monitor-enter p1

    .line 529
    :try_start_0
    monitor-exit p1

    goto :goto_0

    :catchall_0
    move-exception p2

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p2

    :cond_0
    :goto_0
    return-void
.end method

.method public scan(I)V
    .locals 2

    .line 435
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "start scan"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 436
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->getScanStatus()Z

    move-result v0

    if-eqz v0, :cond_0

    return-void

    .line 439
    :cond_0
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->getSearchStatus()Z

    move-result v0

    if-eqz v0, :cond_1

    .line 440
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->cancel()V

    .line 442
    :cond_1
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->checkStatusNormal()Z

    move-result v0

    if-eqz v0, :cond_2

    .line 443
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_2

    # MG4Radio : armer mScanning et le timeout (20 s) avant mRadioTuner.scan(0, false) pour éviter la course avec un callback HAL rapide sur AM.
    if-nez p1, :cond_scan_task

    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    if-eqz v0, :cond_scan_task

    invoke-interface {v0}, Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;->onTunerScanStarted()V

    :cond_scan_task
    .line 444
    new-instance v0, Lcom/saicmotor/radio/manager/RadioStationManager$4;

    invoke-direct {v0, p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager$4;-><init>(Lcom/saicmotor/radio/manager/RadioStationManager;I)V

    const/4 p1, 0x0

    new-array p1, p1, [Ljava/lang/Void;

    .line 471
    invoke-virtual {v0, p1}, Landroid/os/AsyncTask;->execute([Ljava/lang/Object;)Landroid/os/AsyncTask;

    :cond_2
    return-void
.end method

.method public seek(Z)V
    .locals 3

    .line 355
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "seek isForward = "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1, p1}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 356
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->checkStatusSearchAndScan()Z

    move-result v0

    if-eqz v0, :cond_0

    .line 357
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->cancel()V

    .line 359
    :cond_0
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->checkStatusNormal()Z

    move-result v0

    if-eqz v0, :cond_1

    # MG4Radio : armer mSearching et le timeout avant mRadioTuner.seek() pour éviter la course avec un callback HAL rapide (issues #30, #33).
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    if-eqz v0, :cond_2

    invoke-interface {v0}, Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;->onTunerSearchStarted()V

    :cond_2
    .line 360
    new-instance v0, Lcom/saicmotor/radio/manager/RadioStationManager$3;

    invoke-direct {v0, p0, p1}, Lcom/saicmotor/radio/manager/RadioStationManager$3;-><init>(Lcom/saicmotor/radio/manager/RadioStationManager;Z)V

    const/4 p1, 0x0

    new-array p1, p1, [Ljava/lang/Void;

    .line 388
    invoke-virtual {v0, p1}, Landroid/os/AsyncTask;->execute([Ljava/lang/Object;)Landroid/os/AsyncTask;

    :cond_1
    return-void
.end method

.method public setRadioStationManagerListener(Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;)V
    .locals 0

    .line 67
    iput-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    return-void
.end method

.method public setRadioTunerMute(Z)V
    .locals 2

    .line 233
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_0

    .line 234
    monitor-enter v0

    .line 235
    :try_start_0
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v1, p1}, Landroid/hardware/radio/RadioTuner;->setMute(Z)I

    .line 236
    monitor-exit v0

    goto :goto_0

    :catchall_0
    move-exception p1

    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p1

    :cond_0
    :goto_0
    return-void
.end method

.method public setRdsConfig(I)V
    .locals 9

    .line 542
    new-instance v0, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;

    invoke-direct {v0}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;-><init>()V

    shr-int/lit8 v1, p1, 0x4

    const/4 v2, 0x1

    and-int/2addr v1, v2

    const/4 v3, 0x0

    if-ne v1, v2, :cond_0

    move v1, v2

    goto :goto_0

    :cond_0
    move v1, v3

    .line 543
    :goto_0
    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->setmSF(Z)V

    shr-int/lit8 v1, p1, 0x3

    and-int/2addr v1, v2

    if-ne v1, v2, :cond_1

    move v1, v2

    goto :goto_1

    :cond_1
    move v1, v3

    .line 544
    :goto_1
    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->setmTA(Z)V

    shr-int/lit8 v1, p1, 0x2

    and-int/2addr v1, v2

    if-ne v1, v2, :cond_2

    move v1, v2

    goto :goto_2

    :cond_2
    move v1, v3

    .line 545
    :goto_2
    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->setmAF(Z)V

    shr-int/lit8 v1, p1, 0x1

    and-int/2addr v1, v2

    if-ne v1, v2, :cond_3

    move v1, v2

    goto :goto_3

    :cond_3
    move v1, v3

    .line 546
    :goto_3
    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->setmDist(Z)V

    and-int/2addr p1, v2

    if-ne p1, v2, :cond_4

    goto :goto_4

    :cond_4
    move v2, v3

    .line 547
    :goto_4
    invoke-virtual {v0, v2}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->setmRegion(Z)V

    .line 548
    sget-object p1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "rdsConfigInfo = "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->toString()Ljava/lang/String;

    move-result-object v2

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {p1, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 549
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p1, :cond_5

    .line 550
    new-instance v8, Landroid/hardware/radio/RadioManager$RdsConfig;

    const/4 v2, 0x1

    iget-boolean v3, v0, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->mSF:Z

    iget-boolean v4, v0, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->mDist:Z

    iget-boolean v5, v0, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->mRegion:Z

    iget-boolean v6, v0, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->mTA:Z

    iget-boolean v7, v0, Lcom/saicmotor/radio/model/bean/RdsConfigInfo;->mAF:Z

    move-object v1, v8

    invoke-direct/range {v1 .. v7}, Landroid/hardware/radio/RadioManager$RdsConfig;-><init>(ZZZZZZ)V

    invoke-virtual {p1, v8}, Landroid/hardware/radio/RadioTuner;->setRdsConfig(Landroid/hardware/radio/RadioManager$RdsConfig;)I

    :cond_5
    return-void
.end method

.method public setScanStatus(Z)V
    .locals 1

    .line 142
    iput-boolean p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    if-nez p1, :cond_0

    .line 144
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mCancelFinished:Ljava/lang/Object;

    monitor-enter p1

    const/4 v0, 0x0

    .line 145
    :try_start_0
    iput-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mScanning:Z

    .line 146
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mCancelFinished:Ljava/lang/Object;

    invoke-virtual {v0}, Ljava/lang/Object;->notifyAll()V

    .line 147
    monitor-exit p1

    goto :goto_0

    :catchall_0
    move-exception v0

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v0

    :cond_0
    :goto_0
    return-void
.end method

.method public setSearchStatus(Z)V
    .locals 1

    .line 152
    iput-boolean p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    if-nez p1, :cond_0

    .line 154
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mCancelFinished:Ljava/lang/Object;

    monitor-enter p1

    const/4 v0, 0x0

    .line 155
    :try_start_0
    iput-boolean v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mSearching:Z

    .line 156
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mCancelFinished:Ljava/lang/Object;

    invoke-virtual {v0}, Ljava/lang/Object;->notifyAll()V

    .line 157
    monitor-exit p1

    goto :goto_0

    :catchall_0
    move-exception v0

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v0

    :cond_0
    :goto_0
    return-void
.end method

.method public setpara(I[I)I
    .locals 0

    .line 517
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p1, :cond_0

    .line 518
    monitor-enter p1

    .line 520
    :try_start_0
    monitor-exit p1

    goto :goto_0

    :catchall_0
    move-exception p2

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p2

    :cond_0
    :goto_0
    const/4 p1, 0x0

    return p1
.end method

.method public shutdown()V
    .locals 1

    .line 174
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->closeRadio()V

    .line 175
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    if-eqz v0, :cond_0

    const/4 v0, 0x0

    .line 176
    iput-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioStationManagerListener:Lcom/saicmotor/radio/manager/RadioStationManager$RadioStationManagerListener;

    :cond_0
    return-void
.end method

.method public step(Z)V
    .locals 4

    .line 393
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "step isForward = "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1, p1}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 394
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->checkStatusSearchAndScan()Z

    move-result v0

    if-eqz v0, :cond_0

    .line 395
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->cancel()V

    .line 397
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz v0, :cond_2

    .line 398
    monitor-enter v0

    const/4 v1, 0x0

    if-eqz p1, :cond_1

    .line 402
    :try_start_0
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {p1, v1, v1}, Landroid/hardware/radio/RadioTuner;->step(IZ)I

    move-result p1

    .line 406
    sget-object v1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "step DIRECTION_UP ret = "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v2, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object p1

    invoke-virtual {v1, p1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    goto :goto_0

    .line 408
    :cond_1
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    const/4 v2, 0x1

    invoke-virtual {p1, v2, v1}, Landroid/hardware/radio/RadioTuner;->step(IZ)I

    move-result p1

    .line 412
    sget-object v1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "step DIRECTION_DOWN ret = "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v2, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object p1

    invoke-virtual {v1, p1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 415
    :goto_0
    monitor-exit v0

    goto :goto_1

    :catchall_0
    move-exception p1

    monitor-exit v0
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw p1

    :cond_2
    :goto_1
    return-void
.end method

.method public stopTA()V
    .locals 5

    .line 556
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "stopTA"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 570
    invoke-virtual {p0}, Lcom/saicmotor/radio/manager/RadioStationManager;->cancelAnnouncement()V

    .line 572
    :try_start_0
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-static {v0}, Lcom/saicmotor/radio/model/RadioStorage;->getInstance(Landroid/content/Context;)Lcom/saicmotor/radio/model/RadioStorage;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/model/RadioStorage;->getStoredRadioBand()I

    move-result v0

    const/4 v1, 0x4

    if-ne v0, v1, :cond_0

    .line 573
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-static {v0}, Lcom/saicmotor/radio/model/RadioStorage;->getInstance(Landroid/content/Context;)Lcom/saicmotor/radio/model/RadioStorage;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/model/RadioStorage;->getCurrentDabStation()Lcom/android/car/radio/service/RadioDabStation;

    move-result-object v0

    .line 574
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    check-cast v1, Lcom/saicmotor/radio/service/RadioService;

    invoke-virtual {v1, v0}, Lcom/saicmotor/radio/service/RadioService;->tuneRadioDab(Lcom/android/car/radio/service/RadioDabStation;)V

    goto :goto_0

    .line 576
    :cond_0
    sget-object v0, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    const-string v1, "stopDabAnnouncement current band != dab"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 577
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-static {v0}, Lcom/saicmotor/radio/model/RadioStorage;->getInstance(Landroid/content/Context;)Lcom/saicmotor/radio/model/RadioStorage;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/model/RadioStorage;->getStoredRadioBand()I

    move-result v0

    .line 578
    iget-object v1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    invoke-static {v1}, Lcom/saicmotor/radio/model/RadioStorage;->getInstance(Landroid/content/Context;)Lcom/saicmotor/radio/model/RadioStorage;

    move-result-object v1

    invoke-virtual {v1, v0}, Lcom/saicmotor/radio/model/RadioStorage;->getStoredRadioChannel(I)I

    move-result v1

    .line 579
    sget-object v2, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v3, Ljava/lang/StringBuilder;

    invoke-direct {v3}, Ljava/lang/StringBuilder;-><init>()V

    const-string v4, "stopDabAnnouncement current band = "

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v3, v0}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    const-string v4, "__current channel = "

    invoke-virtual {v3, v4}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v3, v1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v3}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v3

    invoke-virtual {v2, v3}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 580
    new-instance v2, Lcom/android/car/radio/service/RadioStation;

    const/4 v3, 0x0

    const/4 v4, 0x0

    invoke-direct {v2, v1, v3, v0, v4}, Lcom/android/car/radio/service/RadioStation;-><init>(IIILcom/android/car/radio/service/RadioRds;)V

    .line 581
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mContext:Landroid/content/Context;

    check-cast v0, Lcom/saicmotor/radio/service/RadioService;

    invoke-virtual {v0, v2}, Lcom/saicmotor/radio/service/RadioService;->tuneRadioTune(Lcom/android/car/radio/service/RadioStation;)V
    :try_end_0
    .catch Ljava/lang/Exception; {:try_start_0 .. :try_end_0} :catch_0

    goto :goto_0

    :catch_0
    move-exception v0

    .line 584
    invoke-virtual {v0}, Ljava/lang/Exception;->printStackTrace()V

    :goto_0
    return-void
.end method

.method public tune(III)I
    .locals 4

    .line 242
    iget-object p2, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    monitor-enter p2

    .line 243
    :try_start_0
    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    .line 244
    move-object v1, v0

    check-cast v1, Ljava/lang/StringBuilder;

    const-string v2, "tune frequency "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    .line 245
    move-object v1, v0

    check-cast v1, Ljava/lang/StringBuilder;

    invoke-virtual {v1, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    .line 246
    move-object v1, v0

    check-cast v1, Ljava/lang/StringBuilder;

    const-string v2, "  band: "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    .line 247
    move-object v1, v0

    check-cast v1, Ljava/lang/StringBuilder;

    invoke-virtual {v1, p3}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    .line 248
    sget-object v1, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v2, Ljava/lang/StringBuilder;

    invoke-direct {v2}, Ljava/lang/StringBuilder;-><init>()V

    const-string v3, "RadioOptions = "

    invoke-virtual {v2, v3}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    check-cast v0, Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {v2, v0}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v2}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {v1, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    const/4 v0, 0x1

    if-ne p3, v0, :cond_0

    .line 250
    sget-object p3, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "tune-->radio_config_type = "

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    sget v2, Lcom/saicmotor/radio/app/RadioApp;->mDabConfig:I

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {p3, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 253
    sget p3, Lcom/saicmotor/radio/app/RadioApp;->mDabConfig:I

    if-eq p3, v0, :cond_0

    .line 254
    div-int/lit8 p1, p1, 0xa

    .line 255
    sget-object p3, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "tune() channel = "

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v0

    invoke-virtual {p3, v0}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    :cond_0
    const/4 p3, -0x1

    .line 259
    :try_start_1
    invoke-static {p3, p1}, Landroid/hardware/radio/ProgramSelector;->createAmFmSelector(II)Landroid/hardware/radio/ProgramSelector;

    move-result-object p1

    .line 260
    iget-object p3, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    check-cast p1, Landroid/hardware/radio/ProgramSelector;

    invoke-virtual {p3, p1}, Landroid/hardware/radio/RadioTuner;->tune(Landroid/hardware/radio/ProgramSelector;)V
    :try_end_1
    .catch Ljava/lang/IllegalArgumentException; {:try_start_1 .. :try_end_1} :catch_0
    .catchall {:try_start_1 .. :try_end_1} :catchall_0

    goto :goto_0

    :catch_0
    move-exception p1

    .line 262
    :try_start_2
    sget-object p3, Lcom/saicmotor/radio/manager/RadioStationManager;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    new-instance v0, Ljava/lang/StringBuilder;

    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V

    const-string v1, "IllegalArgumentException "

    invoke-virtual {v0, v1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {p1}, Ljava/lang/IllegalArgumentException;->getMessage()Ljava/lang/String;

    move-result-object p1

    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object p1

    invoke-virtual {p3, p1}, Lcom/saicmotor/radio/utils/log/Logger;->e(Ljava/lang/String;)V

    :goto_0
    const/4 p1, 0x0

    .line 266
    monitor-exit p2

    return p1

    :catchall_0
    move-exception p1

    .line 267
    monitor-exit p2
    :try_end_2
    .catchall {:try_start_2 .. :try_end_2} :catchall_0

    throw p1
.end method

.method public tuneStop(Z)V
    .locals 1

    .line 534
    iget-object p1, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    if-eqz p1, :cond_0

    .line 535
    monitor-enter p1

    .line 536
    :try_start_0
    iget-object v0, p0, Lcom/saicmotor/radio/manager/RadioStationManager;->mRadioTuner:Landroid/hardware/radio/RadioTuner;

    invoke-virtual {v0}, Landroid/hardware/radio/RadioTuner;->stop()V

    .line 537
    monitor-exit p1

    goto :goto_0

    :catchall_0
    move-exception v0

    monitor-exit p1
    :try_end_0
    .catchall {:try_start_0 .. :try_end_0} :catchall_0

    throw v0

    :cond_0
    :goto_0
    return-void
.end method
