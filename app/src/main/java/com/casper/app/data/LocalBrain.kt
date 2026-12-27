package com.casper.app.data

class LocalBrain {
    fun answer(
        input: String,
        conversationId: String,
        memories: List<String> = emptyList(),
        history: List<ChatTurn> = emptyList()
    ): ChatResponse {
        val s = input.lowercase()
        val matchedMemory = memories.firstOrNull { fact ->
            fact.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length > 2 }
                .any(s::contains)
        }
        val reply = when {
            listOf("ماذا تتذكر", "ما الذي تتذكر", "ذكرياتي", "ماذا حفظت").any(s::contains) ->
                if (memories.isEmpty()) "لم تحفظ لي أي معلومة بعد. يمكنك كتابة «تذكر أن ...» لحفظ معلومة على هذا الهاتف."
                else "هذه المعلومات التي طلبت مني حفظها على هذا الهاتف: ${memories.joinToString("؛ ")}"
            matchedMemory != null ->
                "أتذكر أنك طلبت مني حفظ: $matchedMemory. هل تريد أن نربط هذه المعلومة بما تتحدث عنه الآن؟"
            listOf("مرحبا", "السلام", "أهلا", "اهلا").any(s::contains) ->
                "أهلاً! عدتَ إذن. أخبرني، هل لديك موضوع يستحق النقاش أم جئت لتختبر سرعة بديهتي؟"
            listOf("من أنت", "اسمك", "كاسبر").any(s::contains) ->
                "أنا كاسبر. لست هنا لأوافقك على كل شيء؛ أحب أن أفهم الفكرة وأختبرها قبل الحكم عليها."
            listOf("ملل", "زهقان").any(s::contains) ->
                "لنواجه الملل بتحدٍ صغير: أعطني فكرة تبدو مستحيلة، وسنرى إن كانت كذلك فعلاً."
            listOf("رأيك", "تعتقد", "هل ترى").any(s::contains) ->
                "رأيي المبدئي يحتاج إلى تفاصيل أكثر. ما الذي يجعلك تميل إلى هذا الاستنتاج؟"
            listOf("شكرا", "شكراً").any(s::contains) ->
                "على الرحب! لكن لا تعتبر المجاملة اتفاقاً دائماً؛ قد أعود وأعارضك بعد قليل."
            history.isNotEmpty() ->
                "أتابع حديثنا من ذاكرة هذا الهاتف. لم أجد نموذج GGUF محلياً محمّلاً بعد؛ أضفه من «مساحتي» ثم «نماذج الذكاء الاصطناعي» كي أتمكن من تحليل الأسئلة وتوليد إجابات جديدة دون خادم."
            else ->
                "وصلتني فكرتك. أستطيع حفظ سياق الحديث محلياً، لكن نموذج الذكاء المحلي لم يُحمّل بعد. أضف ملف GGUF من «مساحتي» لتفعيل التحليل والتوليد على الهاتف."
        }
        return ChatResponse(reply, "local", conversationId, "مفكر")
    }
}
