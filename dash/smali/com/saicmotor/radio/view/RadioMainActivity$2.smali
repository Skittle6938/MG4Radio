.class Lcom/saicmotor/radio/view/RadioMainActivity$2;
.super Ljava/lang/Object;
.source "RadioMainActivity.java"

# interfaces
.implements Lcom/saicmotor/radio/listener/UIRequestListener;


# annotations
.annotation system Ldalvik/annotation/EnclosingClass;
    value = Lcom/saicmotor/radio/view/RadioMainActivity;
.end annotation

.annotation system Ldalvik/annotation/InnerClass;
    accessFlags = 0x0
    name = null
.end annotation


# instance fields
.field final synthetic this$0:Lcom/saicmotor/radio/view/RadioMainActivity;


# direct methods
.method constructor <init>(Lcom/saicmotor/radio/view/RadioMainActivity;)V
    .locals 0

    .line 155
    iput-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method


# virtual methods
.method public isMute()Z
    .locals 1

    .line 388
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 389
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/view/fragment/FmFragment;->getAccessoryMuteStatus()Z

    move-result v0

    return v0

    :cond_0
    const/4 v0, 0x1

    return v0
.end method

.method public notifyDabFavoriteListChanged(Ljava/util/List;)V
    .locals 2
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "(",
            "Ljava/util/List<",
            "Lcom/android/car/radio/service/RadioDabStation;",
            ">;)V"
        }
    .end annotation

    .line 330
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    const-string v1, "notifyDabFavoriteListChanged"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 331
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 332
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/DabListFragment;->updateRadioDabFavoriteList(Ljava/util/List;)V

    .line 333
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-virtual {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->getApplication()Landroid/app/Application;

    move-result-object v0

    invoke-static {v0}, Lcom/saicmotor/radio/utils/ViewUtils;->isPortraitSize(Landroid/content/Context;)Z

    move-result v0

    if-eqz v0, :cond_0

    .line 335
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$400(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object v0

    const/16 v1, 0x8

    invoke-virtual {v0, v1}, Landroid/widget/FrameLayout;->setVisibility(I)V

    .line 336
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$500(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object v0

    const/4 v1, 0x0

    invoke-virtual {v0, v1}, Landroid/widget/FrameLayout;->setVisibility(I)V

    .line 339
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    if-eqz v0, :cond_1

    .line 340
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/RadioCardFragment;->updateDabFavoriteList(Ljava/util/List;)V

    :cond_1
    return-void
.end method

.method public notifyDabStationListInfoChanged(Ljava/util/List;)V
    .locals 2
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "(",
            "Ljava/util/List<",
            "Lcom/android/car/radio/service/RadioDabStation;",
            ">;)V"
        }
    .end annotation

    .line 317
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    const-string v1, "notifyDabStationListInfoChanged"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 318
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 319
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/DabListFragment;->updateRadioDabStationList(Ljava/util/List;)V

    .line 320
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-virtual {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->getApplication()Landroid/app/Application;

    move-result-object p1

    invoke-static {p1}, Lcom/saicmotor/radio/utils/ViewUtils;->isPortraitSize(Landroid/content/Context;)Z

    move-result p1

    if-eqz p1, :cond_0

    .line 322
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$400(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    const/16 v0, 0x8

    invoke-virtual {p1, v0}, Landroid/widget/FrameLayout;->setVisibility(I)V

    .line 323
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$500(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    const/4 v0, 0x0

    invoke-virtual {p1, v0}, Landroid/widget/FrameLayout;->setVisibility(I)V

    :cond_0
    return-void
.end method

.method public requestAMScan(I)V
    .locals 1

    .line 396
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 397
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/AmFragment;->setAmScan(I)V

    :cond_0
    return-void
.end method

.method public requestClearDabFavoriteList()V
    .locals 1

    .line 364
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 365
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabFragment;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/view/fragment/DabFragment;->onClearFavoriteList()V

    :cond_0
    return-void
.end method

.method public requestClearFmAmFavoriteList()V
    .locals 2

    .line 239
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1200(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 240
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    check-cast v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;

    iget v0, v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;->mCurrentRadioBand:I

    if-eqz v0, :cond_1

    const/4 v1, 0x1

    if-eq v0, v1, :cond_0

    goto :goto_0

    .line 242
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 243
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/view/fragment/FmFragment;->onClearFavoriteList()V

    goto :goto_0

    .line 247
    :cond_1
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 248
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    invoke-virtual {v0}, Lcom/saicmotor/radio/view/fragment/AmFragment;->onClearFavoriteList()V

    :cond_2
    :goto_0
    return-void
.end method

.method public requestDabFavoriteActiveStation(Lcom/android/car/radio/service/RadioDabStation;)V
    .locals 1

    .line 371
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 372
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/DabListFragment;->updateFavoriteCurrentRadioStation(Lcom/android/car/radio/service/RadioDabStation;)V

    .line 374
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    if-eqz v0, :cond_1

    .line 375
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/RadioCardFragment;->updateActiveRadioDabStation(Lcom/android/car/radio/service/RadioDabStation;)V

    :cond_1
    return-void
.end method

.method public requestDabSearchActiveStation(Lcom/android/car/radio/service/RadioDabStation;)V
    .locals 1

    .line 381
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 382
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/DabListFragment;->updateSearchCurrentRadioStation(Lcom/android/car/radio/service/RadioDabStation;)V

    :cond_0
    return-void
.end method

.method public requestDeleteDabFavorite(Lcom/android/car/radio/service/RadioDabStation;)V
    .locals 2

    .line 346
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    const-string v1, "requestDeleteDabFavorite"

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 347
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 348
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/DabFragment;->onDeleteSelectFavoriteStation(Lcom/android/car/radio/service/RadioDabStation;)V

    :cond_0
    return-void
.end method

.method public requestDeleteFmAmFavorite(Lcom/android/car/radio/service/RadioStation;)V
    .locals 2

    .line 260
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1400(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 261
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1500(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    check-cast v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;

    iget v0, v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;->mCurrentRadioBand:I

    if-eqz v0, :cond_1

    const/4 v1, 0x1

    if-eq v0, v1, :cond_0

    goto :goto_0

    .line 263
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 264
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmFragment;->onDeleteSelectFavoriteStation(Lcom/android/car/radio/service/RadioStation;)V

    goto :goto_0

    .line 268
    :cond_1
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 269
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/AmFragment;->onDeleteSelectFavoriteStation(Lcom/android/car/radio/service/RadioStation;)V

    :cond_2
    :goto_0
    return-void
.end method

.method public requestFmAmFavoriteActiveRadioStation(Lcom/android/car/radio/service/RadioStation;)V
    .locals 1

    .line 190
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 191
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmAmListFragment;->updateFavoriteCurrentRadioStation(Lcom/android/car/radio/service/RadioStation;)V

    :cond_0
    return-void
.end method

.method public requestFmAmSearchActiveRadioStation(Lcom/android/car/radio/service/RadioStation;)V
    .locals 1

    .line 229
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 230
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmAmListFragment;->updateSearchCurrentRadioStation(Lcom/android/car/radio/service/RadioStation;)V

    .line 232
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    if-eqz v0, :cond_1

    .line 233
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/RadioCardFragment;->updateActiveRadioStation(Lcom/android/car/radio/service/RadioStation;)V

    :cond_1
    return-void
.end method

.method public requestSetDabActiveStation(Lcom/android/car/radio/service/RadioDabStation;)V
    .locals 1

    .line 354
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 355
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/DabFragment;->onSetSelectRadioDabStation(Lcom/android/car/radio/service/RadioDabStation;)V

    :cond_0
    return-void
.end method

.method public requestSetFmAmSelectRadioStation(Lcom/android/car/radio/service/RadioStation;)V
    .locals 2

    .line 197
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 198
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$900(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    check-cast v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;

    iget v0, v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;->mCurrentRadioBand:I

    if-eqz v0, :cond_1

    const/4 v1, 0x1

    if-eq v0, v1, :cond_0

    goto :goto_0

    .line 200
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 201
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmFragment;->onSetSelectRadioChannel(Lcom/android/car/radio/service/RadioStation;)V

    goto :goto_0

    .line 205
    :cond_1
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 206
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/AmFragment;->onSetSelectRadioChannel(Lcom/android/car/radio/service/RadioStation;)V

    :cond_2
    :goto_0
    return-void
.end method

.method public requestShowHideDabList(ZI)V
    .locals 3

    .line 300
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "requestShowHideDabList:"

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1, p1}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    const-string v2, "_"

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1, p2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 301
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 302
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object v0

    invoke-virtual {v0, p2}, Lcom/saicmotor/radio/view/fragment/DabListFragment;->setSelectListType(I)V

    .line 304
    :cond_0
    iget-object p2, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p2}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$500(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p2

    if-eqz p2, :cond_2

    const/16 p2, 0x8

    if-eqz p1, :cond_1

    .line 306
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1800(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/DabListFragment;

    move-result-object p1

    if-eqz p1, :cond_2

    const/4 v0, 0x0

    invoke-virtual {p1, v0}, Lcom/saicmotor/radio/view/fragment/DabListFragment;->updateSwitchTypeUI(I)V

    .line 307
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$500(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    invoke-virtual {p1, v0}, Landroid/widget/FrameLayout;->setVisibility(I)V

    .line 308
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$400(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    invoke-virtual {p1, p2}, Landroid/widget/FrameLayout;->setVisibility(I)V

    goto :goto_0

    .line 310
    :cond_1
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$500(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    invoke-virtual {p1, p2}, Landroid/widget/FrameLayout;->setVisibility(I)V

    :cond_2
    :goto_0
    return-void
.end method

.method public requestShowHideFmAmList(ZI)V
    .locals 3

    .line 158
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "requestShowHideFmAmList:"

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1, p1}, Ljava/lang/StringBuilder;->append(Z)Ljava/lang/StringBuilder;

    const-string v2, "_"

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-virtual {v1, p2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 159
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0, p2}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$202(Lcom/saicmotor/radio/view/RadioMainActivity;I)I

    .line 160
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 161
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    invoke-virtual {v0, p2}, Lcom/saicmotor/radio/view/fragment/FmAmListFragment;->setSelectListType(I)V

    .line 163
    :cond_0
    iget-object p2, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p2}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$400(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p2

    if-eqz p2, :cond_2

    const/16 p2, 0x8

    if-eqz p1, :cond_1

    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object p1

    if-eqz p1, :cond_2

    .line 165
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$400(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    const/4 v0, 0x0

    invoke-virtual {p1, v0}, Landroid/widget/FrameLayout;->setVisibility(I)V

    .line 166
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$500(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    invoke-virtual {p1, p2}, Landroid/widget/FrameLayout;->setVisibility(I)V

    goto :goto_0

    .line 168
    :cond_1
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$400(Lcom/saicmotor/radio/view/RadioMainActivity;)Landroid/widget/FrameLayout;

    move-result-object p1

    invoke-virtual {p1, p2}, Landroid/widget/FrameLayout;->setVisibility(I)V

    :cond_2
    :goto_0
    return-void
.end method

.method public requestUpdateFmAmFavoriteList(Ljava/util/List;)V
    .locals 3
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "(",
            "Ljava/util/List<",
            "Lcom/android/car/radio/service/RadioStation;",
            ">;)V"
        }
    .end annotation

    .line 175
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "requestUpdateFmAmFavoriteList:"

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-interface {p1}, Ljava/util/List;->size()I

    move-result v2

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 176
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 177
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmAmListFragment;->updateFavoriteList(Ljava/util/List;)V

    .line 178
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-virtual {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->getApplication()Landroid/app/Application;

    move-result-object v0

    invoke-static {v0}, Lcom/saicmotor/radio/utils/ViewUtils;->isPortraitSize(Landroid/content/Context;)Z

    move-result v0

    if-eqz v0, :cond_0

    .line 180
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$600(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/listener/UIRequestListener;

    move-result-object v0

    const/4 v1, 0x1

    iget-object v2, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v2}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$200(Lcom/saicmotor/radio/view/RadioMainActivity;)I

    move-result v2

    invoke-interface {v0, v1, v2}, Lcom/saicmotor/radio/listener/UIRequestListener;->requestShowHideFmAmList(ZI)V

    .line 183
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    if-eqz v0, :cond_1

    .line 184
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/RadioCardFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/RadioCardFragment;->updateFavoriteList(Ljava/util/List;)V

    :cond_1
    return-void
.end method

.method public requestUpdateFmAmSearchList(Ljava/util/List;)V
    .locals 3
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "(",
            "Ljava/util/List<",
            "Lcom/android/car/radio/service/RadioStation;",
            ">;)V"
        }
    .end annotation

    .line 217
    invoke-static {}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$000()Lcom/saicmotor/radio/utils/log/Logger;

    move-result-object v0

    new-instance v1, Ljava/lang/StringBuilder;

    invoke-direct {v1}, Ljava/lang/StringBuilder;-><init>()V

    const-string v2, "requestUpdateFmAmSearchList:"

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;

    invoke-interface {p1}, Ljava/util/List;->size()I

    move-result v2

    invoke-virtual {v1, v2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;

    invoke-virtual {v1}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;

    move-result-object v1

    invoke-virtual {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;->i(Ljava/lang/String;)V

    .line 218
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    if-eqz v0, :cond_0

    .line 219
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$300(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmAmListFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmAmListFragment;->updateSearchList(Ljava/util/List;)V

    .line 220
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-virtual {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->getApplication()Landroid/app/Application;

    move-result-object p1

    invoke-static {p1}, Lcom/saicmotor/radio/utils/ViewUtils;->isPortraitSize(Landroid/content/Context;)Z

    move-result p1

    if-eqz p1, :cond_0

    .line 222
    iget-object p1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {p1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$600(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/listener/UIRequestListener;

    move-result-object p1

    const/4 v0, 0x1

    iget-object v1, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v1}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$200(Lcom/saicmotor/radio/view/RadioMainActivity;)I

    move-result v1

    invoke-interface {p1, v0, v1}, Lcom/saicmotor/radio/listener/UIRequestListener;->requestShowHideFmAmList(ZI)V

    :cond_0
    return-void
.end method

.method public switchFavoriteWithStation(Lcom/android/car/radio/service/RadioStation;)V
    .locals 2

    .line 280
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1600(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 281
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1700(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/base/BasePresenter;

    move-result-object v0

    check-cast v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;

    iget v0, v0, Lcom/saicmotor/radio/presenter/CarRadioMainPresenter;->mCurrentRadioBand:I

    if-eqz v0, :cond_1

    const/4 v1, 0x1

    if-eq v0, v1, :cond_0

    goto :goto_0

    .line 283
    :cond_0
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 284
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1000(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/FmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/FmFragment;->onSwitchFavoriteWithRadioStation(Lcom/android/car/radio/service/RadioStation;)V

    goto :goto_0

    .line 288
    :cond_1
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    if-eqz v0, :cond_2

    .line 289
    iget-object v0, p0, Lcom/saicmotor/radio/view/RadioMainActivity$2;->this$0:Lcom/saicmotor/radio/view/RadioMainActivity;

    invoke-static {v0}, Lcom/saicmotor/radio/view/RadioMainActivity;->access$1100(Lcom/saicmotor/radio/view/RadioMainActivity;)Lcom/saicmotor/radio/view/fragment/AmFragment;

    move-result-object v0

    invoke-virtual {v0, p1}, Lcom/saicmotor/radio/view/fragment/AmFragment;->onSwitchFavoriteWithRadioStation(Lcom/android/car/radio/service/RadioStation;)V

    :cond_2
    :goto_0
    return-void
.end method
