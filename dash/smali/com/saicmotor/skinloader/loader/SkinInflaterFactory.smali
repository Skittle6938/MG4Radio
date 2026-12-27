.class public Lcom/saicmotor/skinloader/loader/SkinInflaterFactory;
.super Ljava/lang/Object;
.source "SkinInflaterFactory.java"

# interfaces
.implements Landroid/view/LayoutInflater$Factory2;


# static fields
.field private static final TAG:Ljava/lang/String; = "SkinInflaterFactory"


# instance fields
.field private mAppCompatActivity:Landroidx/appcompat/app/AppCompatActivity;

.field private mSkinItemMap:Ljava/util/Map;
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "Ljava/util/Map<",
            "Landroid/view/View;",
            "Lcom/saicmotor/skinloader/SkinItem;",
            ">;"
        }
    .end annotation
.end field


# direct methods
.method public constructor <init>(Landroidx/appcompat/app/AppCompatActivity;)V
    .locals 0

    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    iput-object p1, p0, Lcom/saicmotor/skinloader/loader/SkinInflaterFactory;->mAppCompatActivity:Landroidx/appcompat/app/AppCompatActivity;

    return-void
.end method


# virtual methods
.method public applySkin()V
    .locals 0

    return-void
.end method

.method public clean()V
    .locals 0

    return-void
.end method

.method public dynamicAddFontEnableView(Landroid/app/Activity;Landroid/widget/TextView;)V
    .locals 0

    return-void
.end method

.method public dynamicAddSkinEnableView(Landroid/content/Context;Landroid/view/View;Ljava/lang/String;I)V
    .locals 0

    return-void
.end method

.method public dynamicAddSkinEnableView(Landroid/content/Context;Landroid/view/View;Ljava/util/List;)V
    .locals 0
    .annotation system Ldalvik/annotation/Signature;
        value = {
            "(",
            "Landroid/content/Context;",
            "Landroid/view/View;",
            "Ljava/util/List<",
            "Lcom/saicmotor/skinloader/attr/base/DynamicAttr;",
            ">;)V"
        }
    .end annotation

    return-void
.end method

.method public onCreateView(Landroid/view/View;Ljava/lang/String;Landroid/content/Context;Landroid/util/AttributeSet;)Landroid/view/View;
    .locals 1

    iget-object v0, p0, Lcom/saicmotor/skinloader/loader/SkinInflaterFactory;->mAppCompatActivity:Landroidx/appcompat/app/AppCompatActivity;

    if-nez v0, :cond_0

    const/4 p1, 0x0

    return-object p1

    :cond_0
    invoke-virtual {v0}, Landroidx/appcompat/app/AppCompatActivity;->getDelegate()Landroidx/appcompat/app/AppCompatDelegate;

    move-result-object v0

    invoke-virtual {v0, p1, p2, p3, p4}, Landroidx/appcompat/app/AppCompatDelegate;->createView(Landroid/view/View;Ljava/lang/String;Landroid/content/Context;Landroid/util/AttributeSet;)Landroid/view/View;

    move-result-object p1

    return-object p1
.end method

.method public onCreateView(Ljava/lang/String;Landroid/content/Context;Landroid/util/AttributeSet;)Landroid/view/View;
    .locals 0

    const/4 p1, 0x0

    return-object p1
.end method

.method public removeSkinView(Landroid/view/View;)V
    .locals 0

    return-void
.end method
