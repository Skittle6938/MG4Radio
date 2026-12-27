.class public Lcom/saicmotor/radio/utils/SkinUtil;
.super Ljava/lang/Object;
.source "SkinUtil.java"


# static fields
.field private static final LOG:Lcom/saicmotor/radio/utils/log/Logger;


# direct methods
.method static constructor <clinit>()V
    .locals 2

    .line 15
    new-instance v0, Lcom/saicmotor/radio/utils/log/Logger;

    const-class v1, Lcom/saicmotor/radio/utils/SkinUtil;

    invoke-direct {v0, v1}, Lcom/saicmotor/radio/utils/log/Logger;-><init>(Ljava/lang/Class;)V

    sput-object v0, Lcom/saicmotor/radio/utils/SkinUtil;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    return-void
.end method

.method public constructor <init>()V
    .locals 0

    .line 14
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V

    return-void
.end method

.method static synthetic access$000()Lcom/saicmotor/radio/utils/log/Logger;
    .locals 1

    .line 14
    sget-object v0, Lcom/saicmotor/radio/utils/SkinUtil;->LOG:Lcom/saicmotor/radio/utils/log/Logger;

    return-object v0
.end method

.method public static loadSkin(I)V
    .locals 0

    return-void
.end method
