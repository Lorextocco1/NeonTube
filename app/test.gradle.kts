tasks.register("inspectNewPipe") {
    doLast {
        val commentsClass = org.schabi.newpipe.extractor.comments.CommentsInfoItem::class.java
        commentsClass.declaredMethods.forEach { method ->
            println(method.name)
        }
    }
}
