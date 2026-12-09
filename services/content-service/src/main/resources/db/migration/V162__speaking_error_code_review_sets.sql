-- An error code an examiner marks in a Speaking recording earns the learner an optional review of the code's parent point, but only
-- when Content has a practice set for that point with at least two questions whose wrong options name the code, and only when the
-- learner has completed a lesson that teaches the point. Three codes (SPK_NO_REASON, SPK_OFF_QUESTION, SPK_WRONG_COLLOCATION) had
-- such a set; the other 31 had none, so marking them recorded evidence but never produced a review.
--
-- This gives each of those 31 codes one free-standing practice set of three multiple-choice questions. Every wrong option of every
-- question names the code, so the set is a drill on that one mistake. The sets belong to no lesson or topic and so gate nothing.
--
-- The pronunciation criterion point (DEMO_SPEAKING_CRITERION_PR) is taught by no lesson, so a pronunciation mark could never reach a
-- learner. A short pronunciation lesson is added after the last lesson of the Speaking framework topic and linked to that point.
--
-- This is AI-authored content. It requires review by an IELTS-qualified examiner before it is treated as definitive teaching material.

CREATE TEMP TABLE spk_trap_items (code TEXT, n INT, stem TEXT, a TEXT, b TEXT, c TEXT, correct TEXT, expl TEXT) ON COMMIT DROP;

INSERT INTO spk_trap_items VALUES
-- Grammar
('SPK_TENSE_ERROR', 1, 'Which sentence is correct?', 'Yesterday I go to the market with my mother.', 'Yesterday I went to the market with my mother.', 'Yesterday I will go to the market with my mother.', 'B', 'A finished time such as "yesterday" needs the past simple: went.'),
('SPK_TENSE_ERROR', 2, 'Which sentence is correct?', 'Right now my sister is studying in her room.', 'Right now my sister studied in her room.', 'Right now my sister study in her room.', 'A', 'An action happening at this moment uses the present continuous: is studying.'),
('SPK_TENSE_ERROR', 3, 'Which sentence is correct?', 'I live here since 2019.', 'I lived here since 2019.', 'I have lived here since 2019.', 'C', 'A situation that started in the past and continues now uses the present perfect with "since".'),
('SPK_VERB_FORM', 1, 'Which sentence is correct?', 'I am agree with this idea.', 'I agree with this idea.', 'I agreeing with this idea.', 'B', '"Agree" is already a verb, so it does not need "am".'),
('SPK_VERB_FORM', 2, 'Which sentence is correct?', 'I want to going abroad next year.', 'I want go abroad next year.', 'I want to go abroad next year.', 'C', '"Want" is followed by "to" and the base form of the verb.'),
('SPK_VERB_FORM', 3, 'Which sentence is correct?', 'She can swim very well.', 'She can to swim very well.', 'She can swims very well.', 'A', 'A modal verb such as "can" is followed by the base form without "to".'),
('SPK_SUBJECT_VERB_AGREEMENT', 1, 'Which sentence is correct?', 'My brother work in a bank.', 'My brother works in a bank.', 'My brother working in a bank.', 'B', 'A third person singular subject takes "works" in the present simple.'),
('SPK_SUBJECT_VERB_AGREEMENT', 2, 'Which sentence is correct?', 'There are many people in my town.', 'There is many people in my town.', 'There be many people in my town.', 'A', '"People" is plural, so it takes "are".'),
('SPK_SUBJECT_VERB_AGREEMENT', 3, 'Which sentence is correct?', 'He don''t like crowded places.', 'He not like crowded places.', 'He doesn''t like crowded places.', 'C', 'A third person singular subject takes "doesn''t".'),
('SPK_PLURAL_ENDING', 1, 'Which sentence is correct?', 'I have two sister and one brother.', 'I have two sisters and one brother.', 'I have two sister and one brothers.', 'B', 'After "two" the noun needs a plural ending: sisters.'),
('SPK_PLURAL_ENDING', 2, 'Which sentence is correct?', 'There are many childs in the park.', 'There are many children in the park.', 'There are many childrens in the park.', 'B', '"Child" has the irregular plural "children", which takes no extra -s.'),
('SPK_PLURAL_ENDING', 3, 'Which sentence is correct?', 'Many tourist visit my city every year.', 'Many tourists visits my city every year.', 'Many tourists visit my city every year.', 'C', '"Many" needs a plural noun (tourists) and a plural verb (visit).'),
('SPK_ARTICLE_ERROR', 1, 'Which sentence is correct?', 'I want to be a engineer.', 'I want to be an engineer.', 'I want to be the engineer.', 'B', 'Use "an" before a vowel sound, and "a/an" when you mention a job in general.'),
('SPK_ARTICLE_ERROR', 2, 'Which sentence is correct?', 'I usually go to the school by bus.', 'I usually go to a school by bus.', 'I usually go to school by bus.', 'C', 'We say "go to school" with no article when we mean attending school.'),
('SPK_ARTICLE_ERROR', 3, 'Which sentence is correct?', 'The sun rises in the east.', 'Sun rises in the east.', 'A sun rises in the east.', 'A', 'There is only one sun, so we use "the".'),
('SPK_PREPOSITION_ERROR', 1, 'Which sentence is correct?', 'I am good in English.', 'I am good at English.', 'I am good on English.', 'B', 'We say "good at" a subject or skill.'),
('SPK_PREPOSITION_ERROR', 2, 'Which sentence is correct?', 'My birthday is on 5 May.', 'My birthday is in 5 May.', 'My birthday is at 5 May.', 'A', 'Use "on" with a specific date.'),
('SPK_PREPOSITION_ERROR', 3, 'Which sentence is correct?', 'I am interested on music.', 'I am interested of music.', 'I am interested in music.', 'C', 'We say "interested in".'),
('SPK_WORD_ORDER', 1, 'Which sentence is correct?', 'I always am late for class.', 'I am always late for class.', 'I am late always for class.', 'B', 'A frequency adverb goes after "am/is/are" and before other verbs.'),
('SPK_WORD_ORDER', 2, 'Which sentence is correct?', 'I like very much music.', 'Music like I very much.', 'I like music very much.', 'C', 'The object comes straight after the verb: "like music". "Very much" goes after it.'),
('SPK_WORD_ORDER', 3, 'Which question is correct?', 'Where do you live?', 'Where you do live?', 'Where you live?', 'A', 'A question uses the order: question word, auxiliary, subject, main verb.'),
('SPK_MISSING_SUBJECT_VERB', 1, 'Which sentence is complete?', 'Is a very big city.', 'It is a very big city.', 'It a very big city.', 'B', 'An English sentence needs both a subject (it) and a verb (is).'),
('SPK_MISSING_SUBJECT_VERB', 2, 'Which sentence is complete?', 'My town is very quiet in the evening.', 'My town very quiet in the evening.', 'Is very quiet in the evening.', 'A', 'The sentence needs the verb "is" after the subject "my town".'),
('SPK_MISSING_SUBJECT_VERB', 3, 'Which sentence is complete?', 'I like my hometown because near the sea.', 'I like my hometown because is near the sea.', 'I like my hometown because it is near the sea.', 'C', 'After "because" the clause still needs its own subject: it.'),
('SPK_RUN_ON_SENTENCE', 1, 'Which answer joins the ideas clearly?', 'I like cooking I cook every weekend I invite friends.', 'I like cooking, so I cook every weekend and often invite friends.', 'I like cooking I cook every weekend, I invite friends.', 'B', 'Link the ideas with words such as "so" and "and" instead of running them together.'),
('SPK_RUN_ON_SENTENCE', 2, 'Which answer joins the ideas clearly?', 'My city is big it has many shops it is noisy.', 'My city is big, it has many shops, it is noisy.', 'My city is big and has many shops, but it is noisy.', 'C', 'Use "and" to add and "but" to contrast, so the listener hears how the ideas relate.'),
('SPK_RUN_ON_SENTENCE', 3, 'Which answer separates the ideas clearly?', 'I study English because I want to work abroad. I also like watching English films.', 'I study English I want to work abroad I like watching English films.', 'I study English, I want to work abroad, I like watching English films.', 'A', 'Finish one idea before starting the next; a short pause and a new sentence help the listener.'),
('SPK_COMPLEX_STRUCTURE_ERROR', 1, 'Which sentence is correct?', 'Although it was raining, but we went out.', 'Although it was raining, we went out.', 'Although it was raining, however we went out.', 'B', '"Although" already shows the contrast, so do not add "but" or "however".'),
('SPK_COMPLEX_STRUCTURE_ERROR', 2, 'Which sentence is correct?', 'The man who lives next door is a doctor.', 'The man who lives next door he is a doctor.', 'The man lives next door who is a doctor.', 'A', 'In a relative clause, "who" replaces the subject, so do not repeat it with "he".'),
('SPK_COMPLEX_STRUCTURE_ERROR', 3, 'Which sentence is correct?', 'If I will have time, I will visit you.', 'If I have time, I will visit you.', 'If I had time, I will visit you.', 'B', 'A real future condition uses the present simple after "if" and "will" in the main clause.'),
('SPK_SIMPLE_STRUCTURES_ONLY', 1, 'The examiner asks: "Do you like your job?" Which answer shows the widest range of structures?', 'Yes. I like it. It is good. I have friends.', 'Yes, I do, because I work with friends who make the day enjoyable.', 'Yes. My job. Good job.', 'B', 'B joins ideas with "because" and a relative clause ("who make..."), which shows more range than short simple sentences.'),
('SPK_SIMPLE_STRUCTURES_ONLY', 2, 'Which answer shows the widest range of structures?', 'I like tea. I drink tea. Tea is good.', 'I like tea. It is hot. It is nice.', 'I like tea because it helps me relax when I have had a busy day.', 'C', 'C combines a reason clause with a present perfect clause; A and B repeat short simple sentences.'),
('SPK_SIMPLE_STRUCTURES_ONLY', 3, 'Which answer shows the widest range of structures?', 'If the weather is good, I usually walk to work, although it takes longer.', 'The weather is good. I walk to work. It takes longer.', 'Weather good. Walk. Longer.', 'A', 'A uses a conditional clause and a concession clause in one sentence.'),
-- Vocabulary
('SPK_WORD_CHOICE', 1, 'Which sentence uses the right word?', 'Can you lend me your pen?', 'Can you borrow me your pen?', 'Can you take me your pen?', 'A', 'You lend something to someone else and borrow it from them.'),
('SPK_WORD_CHOICE', 2, 'Which sentence uses the right word?', 'I like to look films at the cinema.', 'I like to watch films at the cinema.', 'I like to hear films at the cinema.', 'B', 'We watch films and TV; "look" and "hear" do not fit.'),
('SPK_WORD_CHOICE', 3, 'Which sentence uses the right word?', 'He told that he was tired.', 'He spoke that he was tired.', 'He said that he was tired.', 'C', '"Said" can be followed by "that"; "told" needs a person (told me).'),
('SPK_WORD_FORM', 1, 'Which sentence uses the right word form?', 'I am very interest in history.', 'I am very interested in history.', 'I am very interesting in history.', 'B', 'Use "interested" for how a person feels and "interesting" for the thing.'),
('SPK_WORD_FORM', 2, 'Which sentence uses the right word form?', 'She is a very successful businesswoman.', 'She is a very success businesswoman.', 'She is a very successfully businesswoman.', 'A', 'A noun is described by an adjective: successful.'),
('SPK_WORD_FORM', 3, 'Which sentence uses the right word form?', 'He speaks English very good.', 'He speaks English very goodly.', 'He speaks English very well.', 'C', 'A verb is described by an adverb: well.'),
('SPK_L1_TRANSLATION', 1, 'Which is the natural English for "Trời mưa to"?', 'The rain is big today.', 'It is raining heavily today.', 'The sky rains big today.', 'B', 'English says "raining heavily", not "big rain". Think of the idea, not the Vietnamese words.'),
('SPK_L1_TRANSLATION', 2, 'Which is the natural English for "Tôi đi chơi với bạn"?', 'I go play with my friends.', 'I walk play with my friends.', 'I go out with my friends.', 'C', '"Go out" is the natural phrase for spending time with friends.'),
('SPK_L1_TRANSLATION', 3, 'Which is the natural English for "Công việc của tôi rất bận"?', 'My job is busy very much.', 'I am very busy at work.', 'My work is busy very much.', 'B', 'In English the person is busy, and the amount goes before the adjective.'),
('SPK_REPETITIVE_WORD', 1, 'Which answer avoids repeating the same word?', 'It is a nice city. The people are nice. The food is nice too.', 'It is a lovely city. The people are friendly and the food is delicious.', 'It is nice, nice and very nice.', 'B', 'B uses a different precise word for each idea.'),
('SPK_REPETITIVE_WORD', 2, 'Which answer avoids repeating the same word?', 'I enjoy many kinds of music, such as pop, rock and jazz.', 'I like music. I like pop. I like rock.', 'I like, like music, I really like it.', 'A', 'A names the kinds of music in one sentence and uses "enjoy" instead of repeating "like".'),
('SPK_REPETITIVE_WORD', 3, 'Which answer avoids repeating the same word?', 'The film was good, the actors were good, and the story was good.', 'The film was very good, very very good.', 'The film was great, the actors were convincing, and the story was gripping.', 'C', 'C replaces "good" with a more specific word each time.'),
('SPK_MISUSED_IDIOM', 1, 'It was raining very hard. Which idiom fits?', 'It was raining cats and dogs.', 'It was raining a piece of cake.', 'It was raining under the weather.', 'A', '"Raining cats and dogs" means raining very heavily.'),
('SPK_MISUSED_IDIOM', 2, 'You feel slightly ill. Which phrase fits?', 'I am over the moon today.', 'I am under the weather today.', 'I am a piece of cake today.', 'B', '"Under the weather" means slightly ill.'),
('SPK_MISUSED_IDIOM', 3, 'The test was very easy. Which phrase fits?', 'The test was cats and dogs.', 'The test was under the weather.', 'The test was a piece of cake.', 'C', '"A piece of cake" means very easy.'),
('SPK_WRONG_REGISTER', 1, 'Part 3: "Should children use phones at school?" Which answer suits the test?', 'No way, phones are totally rubbish for kids, mate.', 'I do not think so, because phones can distract students from learning.', 'Verily, such devices are detrimental to pupils.', 'B', 'Part 3 calls for clear, neutral English: not slang and not over-formal.'),
('SPK_WRONG_REGISTER', 2, 'The examiner is a stranger. How should you greet them?', 'Hey dude, what is up?', 'Good morning. Nice to meet you.', 'Salutations, esteemed examiner.', 'B', 'A polite, neutral greeting suits a first meeting.'),
('SPK_WRONG_REGISTER', 3, 'Which answer suits the test?', 'Gonna be honest, the exam was totally lame.', 'It is with great regret that I deem the exam abominable.', 'To be honest, I found the exam rather difficult.', 'C', 'C is polite and natural; A is too casual and B is too formal.'),
('SPK_IMPRECISE_WORD', 1, 'Which word is more precise than "very big"?', 'big big', 'enormous', 'not small', 'B', '"Enormous" says exactly how big something is.'),
('SPK_IMPRECISE_WORD', 2, 'Which sentence is the most precise?', 'The food was delicious and full of flavour.', 'The food was very very good.', 'The food was good, really good.', 'A', 'Specific words such as "delicious" show more vocabulary than "very good".'),
('SPK_IMPRECISE_WORD', 3, 'Which sentence is more precise than "I was very tired"?', 'I was very, very tired after the trip.', 'I was tired tired after the trip.', 'I was exhausted after the long trip.', 'C', '"Exhausted" is a precise word; repeating "very" is not.'),
('SPK_REPAIR_FAILURE', 1, 'You forget the word "pharmacy". What is the best way to continue?', 'Say "the shop where you buy medicine".', 'Stay silent until you remember it.', 'Say the word in Vietnamese.', 'A', 'Describing the word keeps you speaking and shows that you can paraphrase.'),
('SPK_REPAIR_FAILURE', 2, 'You cannot remember the word "umbrella". What should you do?', 'Stop talking and wait.', 'Say "I forgot, sorry" and change the topic.', 'Say "the thing you hold above your head when it rains".', 'C', 'Explaining the missing word lets you finish your idea.'),
('SPK_REPAIR_FAILURE', 3, 'You use a wrong word and notice it. What is a good way to fix it?', 'Say "What I mean is..." and say it another way.', 'Ignore it and stop speaking.', 'Apologise several times.', 'A', 'A short repair phrase corrects the mistake without breaking the flow.'),
-- Fluency and coherence
('SPK_FILLER_OVERUSE', 1, 'You need time to think. What is the best thing to say?', 'Um... uh... um... er... um...', 'That is an interesting question. Let me think for a moment.', 'Er, er, er, I mean, um.', 'B', 'A short natural phrase gives thinking time; repeated "um" breaks the flow.'),
('SPK_FILLER_OVERUSE', 2, 'Which answer sounds the most fluent?', 'Like, um, I like music, like, you know.', 'Um, er, music, um, yes.', 'I enjoy music, especially pop, because it helps me relax.', 'C', 'C has no unnecessary fillers and gives a reason.'),
('SPK_FILLER_OVERUSE', 3, 'Which answer uses a filler naturally?', 'Well, I would say that travelling by train is more comfortable.', 'Um, um, um, um, I, um, think...', 'Er... err... uh... well... um...', 'A', 'One short opener such as "Well, I would say" is natural; a string of fillers is not.'),
('SPK_NO_LINKER', 1, 'Which answer connects its ideas?', 'I like cooking. I cook every day. It is fun.', 'I like cooking, so I cook every day, and it is a lot of fun.', 'Cooking. Every day. Fun.', 'B', 'B joins the ideas with "so" and "and".'),
('SPK_NO_LINKER', 2, 'Which answer connects its ideas?', 'My city is small but quiet, so I really like it.', 'My city small. Quiet. I like.', 'My city is small. It is quiet. I like it. Yes.', 'A', 'A links the ideas with "but" and "so" instead of listing separate short sentences.'),
('SPK_NO_LINKER', 3, 'Which answer has a clear order?', 'Wash rice. Cook. Vegetables.', 'I wash rice I cook vegetables.', 'First, I wash the rice. Then I cook it, and finally I add vegetables.', 'C', 'Sequence words (first, then, finally) show the order of the steps.'),
('SPK_WRONG_LINKER', 1, 'Choose the best linker: "I love the city, ______ it is very expensive."', 'because', 'but', 'so', 'B', 'The two ideas contrast, so "but" is the right linker.'),
('SPK_WRONG_LINKER', 2, 'Choose the best linker: "It was raining, ______ we stayed at home."', 'although', 'but', 'so', 'C', 'Staying at home is a result of the rain, so "so" is the right linker.'),
('SPK_WRONG_LINKER', 3, 'Choose the best linker: "I like my job ______ the people are friendly."', 'because', 'but', 'although', 'A', 'The second idea is the reason for the first, so "because" is the right linker.'),
('SPK_OFF_TOPIC_DIGRESSION', 1, 'Question: "Do you like your hometown?" Which answer stays on the topic?', 'I like it because it is peaceful. By the way, my cousin bought a new car last week and it is red.', 'Yes, I do, because it is peaceful and the people are kind.', 'My favourite food is pho. I eat it every morning.', 'B', 'B answers the question and stays on it; A and C leave the topic.'),
('SPK_OFF_TOPIC_DIGRESSION', 2, 'Question: "What do you do in your free time?" Which answer stays on the topic?', 'I usually go swimming or read. It helps me relax after work.', 'I read. Speaking of books, the government should build more libraries, and taxes are too high.', 'Free time is a concept that many philosophers have discussed for centuries.', 'A', 'A says what you do and why; B and C drift away from the question.'),
('SPK_OFF_TOPIC_DIGRESSION', 3, 'Question: "Describe your best friend." Which answer stays on the topic?', 'My best friend is Lan, but first I will tell you about my old school and my teacher.', 'My best friend is Lan. Anyway, football is more popular than basketball.', 'My best friend is Lan. She is kind, funny and always helps me.', 'C', 'C keeps describing the friend.'),
('SPK_REPEATED_IDEA', 1, 'Which answer adds a new idea after the reason? "Why do you like reading?"', 'I like reading because it is relaxing. It relaxes me. It is relaxing for me.', 'I like reading because it is relaxing, and it also helps me learn new words.', 'I like reading because I like it.', 'B', 'B gives a second, different reason; A and C say the same thing again.'),
('SPK_REPEATED_IDEA', 2, 'Which answer develops the idea instead of repeating it?', 'The city is crowded. It has so many people. Very many people.', 'The city is crowded and has crowds of people.', 'The city is crowded because many people work there, and the traffic is heavy at rush hour.', 'C', 'C explains why the city is crowded and adds a result.'),
('SPK_REPEATED_IDEA', 3, 'Which answer develops the idea instead of repeating it?', 'Exercise is good for health because it strengthens the heart, and it also reduces stress.', 'Exercise is good for health. It is good for your body. It is healthy.', 'Exercise is healthy and good, good for health.', 'A', 'A gives two separate reasons; B and C only repeat that exercise is healthy.'),
('SPK_UNDEVELOPED_IDEA', 1, 'Which answer develops the idea best? "Do you enjoy travelling?"', 'Yes, I do. It is fun.', 'Yes, I do, because I can try new food. For example, last year I tried street food in Hue and loved it.', 'Yes.', 'B', 'B gives a reason and a specific example.'),
('SPK_UNDEVELOPED_IDEA', 2, 'Which answer develops the idea best?', 'I like my school. It is good.', 'My school is good.', 'I like my school because the teachers are supportive. For instance, my English teacher stayed after class to help me.', 'C', 'C supports the opinion with a reason and an example.'),
('SPK_UNDEVELOPED_IDEA', 3, 'Which answer includes an example?', 'I often use public transport, for example the bus, because it is cheaper than a taxi.', 'I often use public transport. It is okay.', 'Transport is useful.', 'A', 'A names an example and gives a reason.'),
-- Pronunciation
('SPK_ENDING_SOUNDS', 1, 'How is "walked" pronounced?', 'It ends with the sound /t/: /wɔːkt/.', 'It ends with an extra syllable: /wɔːkɪd/.', 'The -ed is silent: /wɔːk/.', 'A', 'After the voiceless sound /k/, -ed is pronounced /t/. Do not drop it.'),
('SPK_ENDING_SOUNDS', 2, 'Which word ends with the sound /z/?', 'friends', 'cats', 'books', 'A', '"Friends" ends with /z/; "cats" and "books" end with /s/.'),
('SPK_ENDING_SOUNDS', 3, 'Which is the correct pronunciation of "asked"?', '/ɑːskt/, with a final /t/', '/ɑːsk/, with no final /t/', '/ɑːskɪd/, with an extra syllable', 'A', 'The final /t/ marks the past tense and should be heard.'),
('SPK_SOUND_SUBSTITUTION', 1, 'Which word starts with the sound /θ/ (tongue between the teeth)?', 'sink', 'think', 'zing', 'B', '"Think" starts with /θ/. "Sink" starts with /s/, which is a different word.'),
('SPK_SOUND_SUBSTITUTION', 2, 'Which word starts with the sound /l/?', 'right', 'light', 'write', 'B', '"Light" starts with /l/; "right" and "write" start with /r/.'),
('SPK_SOUND_SUBSTITUTION', 3, 'Which word has the LONG vowel /iː/?', 'ship', 'sheep', 'sit', 'B', '"Sheep" has the long vowel /iː/; "ship" and "sit" have the short /ɪ/.'),
('SPK_WORD_STRESS', 1, 'Where is the main stress in "photograph"?', 'phoTOgraph', 'PHOtograph', 'photoGRAPH', 'B', 'The stress is on the first syllable: PHOtograph.'),
('SPK_WORD_STRESS', 2, 'Where is the main stress in "important"?', 'IMportant', 'imPORtant', 'importANT', 'B', 'The stress is on the second syllable: imPORtant.'),
('SPK_WORD_STRESS', 3, 'Which word is correctly stressed?', 'comFORtable', 'comforTAble', 'COMfortable', 'C', 'The stress is on the first syllable: COMfortable.'),
('SPK_SENTENCE_STRESS', 1, 'In "I want to go to the market", which words are normally stressed?', 'The content words: want, go, market', 'Every word equally', 'Only the small words: I, to, the', 'A', 'Content words carry the meaning, so they are stressed; small function words are said quickly.'),
('SPK_SENTENCE_STRESS', 2, 'You want to stress that you went to Paris, not London. Which sentence does that?', 'I went TO Paris last year.', 'I went to PARIS last year.', 'I WENT TO PARIS LAST YEAR.', 'B', 'Stress the word that carries the new information: PARIS.'),
('SPK_SENTENCE_STRESS', 3, 'Which words are usually NOT stressed in a sentence?', 'Nouns and main verbs', 'Function words such as a, the, of, to', 'Negatives such as not and never', 'B', 'Function words are usually said quickly and weakly.'),
('SPK_FLAT_INTONATION', 1, 'Which intonation is usual at the end of a yes/no question such as "Do you like coffee?"', 'The voice rises.', 'The voice stays flat.', 'The voice falls sharply.', 'A', 'A yes/no question usually ends with a rising tone.'),
('SPK_FLAT_INTONATION', 2, 'How does your voice usually end a statement such as "I live in Hanoi."?', 'It goes down at the end.', 'It stays on one flat note.', 'It goes up like a question.', 'A', 'A statement usually ends with a falling tone, which tells the listener you have finished.'),
('SPK_FLAT_INTONATION', 3, 'How can you make a long answer sound less flat?', 'Say every word on the same note.', 'Speak as fast as possible.', 'Raise or lower your pitch on the important words.', 'C', 'Changing pitch on key words gives your speech natural rhythm and meaning.'),
('SPK_CONNECTED_SPEECH', 1, 'How do native speakers usually say "pick it up"?', 'As three separate words with a pause between each', 'Linked together, like "pickitup"', 'With a long pause after every sound', 'B', 'The final consonant of one word links to the vowel of the next.'),
('SPK_CONNECTED_SPEECH', 2, 'In "an apple", how do the two words connect?', 'The /n/ links to the vowel, like "a-napple".', 'There is a pause between "an" and "apple".', 'The /n/ is dropped.', 'A', 'The final /n/ moves across to the vowel that follows it.'),
('SPK_CONNECTED_SPEECH', 3, 'Which advice helps with connected speech?', 'Pause after every single word.', 'Drop the final sound of every word.', 'Speak in meaningful phrases and link a final consonant to the next vowel.', 'C', 'Phrases and linked sounds make speech smooth and easy to follow.');

DO $$
DECLARE
    item RECORD;
    code_row RECORD;
    package_id UUID;
    version_id UUID;
    section_id UUID;
    question_id UUID;
    question_version_id UUID;
    point_id UUID;
    question_no BIGINT;
BEGIN
    FOR code_row IN SELECT DISTINCT code FROM spk_trap_items ORDER BY code LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM content_packages WHERE code = 'SPK-TRAP-' || substring(code_row.code FROM 5));
        SELECT kp.id INTO point_id FROM error_types et JOIN knowledge_points kp ON kp.id = et.knowledge_point_id
         WHERE et.code = code_row.code AND et.status = 'ACTIVE' AND kp.status = 'ACTIVE';
        IF point_id IS NULL THEN
            RAISE EXCEPTION 'The active error code % has no active parent knowledge point', code_row.code;
        END IF;

        package_id := gen_random_uuid();
        version_id := gen_random_uuid();
        section_id := gen_random_uuid();
        INSERT INTO content_packages (id, code, title, package_type, topic_id, status)
        SELECT package_id, 'SPK-TRAP-' || substring(code_row.code FROM 5), 'Luyện thêm: ' || et.name, 'PRACTICE_SET', NULL, 'PUBLISHED'
          FROM error_types et WHERE et.code = code_row.code;
        INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
        VALUES (version_id, package_id, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
        UPDATE content_packages SET current_published_version_id = version_id WHERE id = package_id;
        INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
        SELECT section_id, version_id, p.title, 'SPEAKING', 1 FROM content_packages p WHERE p.id = package_id;

        FOR item IN SELECT * FROM spk_trap_items WHERE code = code_row.code ORDER BY n LOOP
            question_id := gen_random_uuid();
            question_version_id := gen_random_uuid();
            UPDATE code_counters SET next_number = next_number + 1
            WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO question_no;
            -- Codes follow creation order, so each question records its own creation time, not the transaction's.
            INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
            VALUES (question_id, 'MULTIPLE_CHOICE', 'SPEAKING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(question_no::text, 6, '0'),
                    clock_timestamp());
            -- Every wrong option names the code, so a wrong answer is evidence against the point that code belongs to.
            INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                           explanation, difficulty, status)
            VALUES (question_version_id, question_id, 1, item.stem,
                    jsonb_build_array(
                        jsonb_build_object('optionKey', 'A', 'content', item.a, 'sortOrder', 1),
                        jsonb_build_object('optionKey', 'B', 'content', item.b, 'sortOrder', 2),
                        jsonb_build_object('optionKey', 'C', 'content', item.c, 'sortOrder', 3)),
                    jsonb_build_object('type', 'CHOICE', 'correct', item.correct, 'distractors',
                        (SELECT jsonb_object_agg(k, item.code) FROM unnest(ARRAY['A', 'B', 'C']) AS k WHERE k <> item.correct)),
                    1, item.expl, 'MEDIUM', 'PUBLISHED');
            UPDATE questions SET current_published_version_id = question_version_id WHERE id = question_id;
            INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
            VALUES (question_version_id, point_id, 1.0);
            INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
            VALUES (gen_random_uuid(), section_id, question_version_id, item.n, 1.0);
        END LOOP;
    END LOOP;
END $$;

-- ---------------------------------------------------------------------------------------------------------------------
-- Pronunciation lesson: the review of a pronunciation mark sends the learner to a completed lesson that teaches the point.
-- ---------------------------------------------------------------------------------------------------------------------
DO $$
DECLARE
    topic UUID;
    point_id UUID;
    lesson UUID := gen_random_uuid();
    text_block UUID := gen_random_uuid();
    exercise_block UUID := gen_random_uuid();
    question_id UUID;
    question_version_id UUID;
    question_no BIGINT;
    package_id UUID := gen_random_uuid();
    version_id UUID := gen_random_uuid();
    section_id UUID := gen_random_uuid();
    item RECORD;
    lesson_text TEXT := E'Phát âm là một trong bốn tiêu chí chấm Speaking. Bạn không cần giọng bản ngữ, nhưng người nghe phải hiểu bạn dễ dàng.\n\n**1. Trọng âm của từ.** Từ có hai âm tiết trở lên có một âm nhấn mạnh hơn: "PHOtograph", "phoTOgrapher". Tra trọng âm khi học từ mới.\n\n**2. Âm cuối.** Đọc rõ âm cuối: "friends" có /z/, "walked" có /t/. Người nói tiếng Việt hay bỏ âm cuối nhất, nên hãy luyện chậm từng từ rồi tăng tốc.\n\n**3. Nhấn câu và ngữ điệu.** Nhấn các từ mang nghĩa (danh từ, động từ chính, tính từ) và đọc lướt các từ chức năng (a, the, to, of). Lên giọng ở câu hỏi yes/no, xuống giọng ở cuối câu trần thuật.\n\n**4. Nối âm.** Nối phụ âm cuối với nguyên âm của từ sau: "pick it up" nghe như "pi-ki-tup". Nói theo cụm ý thay vì từng chữ.';
BEGIN
    IF EXISTS (SELECT 1 FROM lessons WHERE code = 'SPK-PR-1') THEN
        RETURN;
    END IF;
    BEGIN
        SELECT id INTO topic FROM topics WHERE code = 'SPEAKING_FRAMEWORK';
        SELECT id INTO point_id FROM knowledge_points WHERE code = 'DEMO_SPEAKING_CRITERION_PR' AND status = 'ACTIVE';
        IF topic IS NULL OR point_id IS NULL THEN
            RAISE EXCEPTION 'The Speaking framework topic and its active pronunciation point are required';
        END IF;

        INSERT INTO lessons (id, topic_id, code, title, summary, sort_order, status, summary_markdown, estimated_minutes)
        VALUES (lesson, topic, 'SPK-PR-1', 'Phát âm: trọng âm, âm cuối và ngữ điệu', '',
                (SELECT COALESCE(max(sort_order), 0) + 1 FROM lessons WHERE topic_id = topic), 'PUBLISHED', lesson_text, 8);
        INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES (lesson, point_id);
        INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type, text_content)
        VALUES (text_block, lesson, 1, 'TEXT', lesson_text), (exercise_block, lesson, 2, 'EXERCISE', NULL);
        INSERT INTO lesson_block_knowledge_points (block_id, knowledge_point_id) VALUES (text_block, point_id);

        FOR item IN SELECT * FROM (VALUES
            (1, 'Where is the main stress in "photographer"?', 'PHOtographer', 'phoTOgrapher', 'photoGRAPHer', 'B',
             'The stress is on the second syllable: phoTOgrapher. It differs from "PHOtograph".'),
            (2, 'Which is a good way to practise final sounds?', 'Say each word slowly, then speed up, and record yourself.', 'Skip final sounds because listeners can guess them.', 'Whisper the final sounds.', 'A',
             'Slow, recorded practice lets you hear whether the final sound is really there.')
        ) AS t(n, stem, a, b, c, correct, expl) LOOP
            question_id := gen_random_uuid();
            question_version_id := gen_random_uuid();
            UPDATE code_counters SET next_number = next_number + 1
            WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO question_no;
            INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
            VALUES (question_id, 'MULTIPLE_CHOICE', 'SPEAKING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(question_no::text, 6, '0'),
                    clock_timestamp());
            INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                           explanation, difficulty, status)
            VALUES (question_version_id, question_id, 1, item.stem,
                    jsonb_build_array(
                        jsonb_build_object('optionKey', 'A', 'content', item.a, 'sortOrder', 1),
                        jsonb_build_object('optionKey', 'B', 'content', item.b, 'sortOrder', 2),
                        jsonb_build_object('optionKey', 'C', 'content', item.c, 'sortOrder', 3)),
                    jsonb_build_object('type', 'CHOICE', 'correct', item.correct), 1, item.expl, 'MEDIUM', 'PUBLISHED');
            UPDATE questions SET current_published_version_id = question_version_id WHERE id = question_id;
            INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
            VALUES (question_version_id, point_id, 1.0);
            INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order)
            VALUES (exercise_block, question_version_id, item.n);
        END LOOP;

        -- Every lesson of a topic with a final test offers its own Practice.
        INSERT INTO content_packages (id, code, title, package_type, topic_id, lesson_id, status)
        VALUES (package_id, 'SPK-PS-PR', 'Luyện phát âm: trọng âm, âm cuối và ngữ điệu', 'PRACTICE_SET', NULL, lesson, 'PUBLISHED');
        INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
        VALUES (version_id, package_id, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
        UPDATE content_packages SET current_published_version_id = version_id WHERE id = package_id;
        INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
        VALUES (section_id, version_id, 'Luyện phát âm: trọng âm, âm cuối và ngữ điệu', 'SPEAKING', 1);
        FOR item IN SELECT * FROM (VALUES
            (1, 'Where is the main stress in "computer"?', 'COMputer', 'comPUter', 'compuTER', 'B',
             'The stress is on the second syllable: comPUter.'),
            (2, 'Which sound ends the word "played"?', '/t/', '/d/', '/ɪd/', 'B',
             'After a voiced sound such as /eɪ/, -ed is pronounced /d/.'),
            (3, 'Which question usually ends with a rising tone?', 'Where do you live?', 'Do you live in Hanoi?', 'Tell me about your home.', 'B',
             'A yes/no question usually rises at the end.')
        ) AS t(n, stem, a, b, c, correct, expl) LOOP
            question_id := gen_random_uuid();
            question_version_id := gen_random_uuid();
            UPDATE code_counters SET next_number = next_number + 1
            WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO question_no;
            INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
            VALUES (question_id, 'MULTIPLE_CHOICE', 'SPEAKING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(question_no::text, 6, '0'),
                    clock_timestamp());
            INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                           explanation, difficulty, status)
            VALUES (question_version_id, question_id, 1, item.stem,
                    jsonb_build_array(
                        jsonb_build_object('optionKey', 'A', 'content', item.a, 'sortOrder', 1),
                        jsonb_build_object('optionKey', 'B', 'content', item.b, 'sortOrder', 2),
                        jsonb_build_object('optionKey', 'C', 'content', item.c, 'sortOrder', 3)),
                    jsonb_build_object('type', 'CHOICE', 'correct', item.correct), 1, item.expl, 'MEDIUM', 'PUBLISHED');
            UPDATE questions SET current_published_version_id = question_version_id WHERE id = question_id;
            INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
            VALUES (question_version_id, point_id, 1.0);
            INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
            VALUES (gen_random_uuid(), section_id, question_version_id, item.n, 1.0);
        END LOOP;
    END;
END $$;

-- Refuse to finish unless each of the 31 codes has a set that Learning can pick: three published questions in one practice set,
-- at least two of whose wrong options name the code, and a lesson that teaches the code's parent point.
DO $$
BEGIN
    IF (SELECT count(*) FROM content_packages WHERE code LIKE 'SPK-TRAP-%') <> 31 THEN
        RAISE EXCEPTION 'Expected one practice set for each of the 31 Speaking error codes';
    END IF;
    IF EXISTS (
        SELECT 1 FROM content_packages p
        WHERE p.code LIKE 'SPK-TRAP-%'
          AND (SELECT count(*) FROM content_sections s JOIN section_questions sq ON sq.section_id = s.id
               WHERE s.package_version_id = p.current_published_version_id) < 3
    ) THEN
        RAISE EXCEPTION 'Every Speaking error code practice set needs at least three questions';
    END IF;
    IF EXISTS (
        SELECT 1 FROM error_types et
        WHERE et.code LIKE 'SPK\_%' AND et.status = 'ACTIVE'
          AND et.code NOT IN ('SPK_NO_REASON', 'SPK_OFF_QUESTION', 'SPK_WRONG_COLLOCATION')
          AND (SELECT count(DISTINCT sq.question_version_id) FROM content_packages p
               JOIN content_sections s ON s.package_version_id = p.current_published_version_id
               JOIN section_questions sq ON sq.section_id = s.id
               JOIN question_versions qv ON qv.id = sq.question_version_id
               WHERE p.package_type = 'PRACTICE_SET' AND p.status = 'PUBLISHED'
                 AND jsonb_typeof(qv.answer_spec->'distractors') = 'object'
                 AND EXISTS (SELECT 1 FROM jsonb_each_text(qv.answer_spec->'distractors') d WHERE d.value = et.code)) < 2
    ) THEN
        RAISE EXCEPTION 'Every active Speaking error code needs a practice set with at least two questions that name it';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM lesson_knowledge_points lkp JOIN knowledge_points kp ON kp.id = lkp.knowledge_point_id
        JOIN lessons l ON l.id = lkp.lesson_id
        WHERE kp.code = 'DEMO_SPEAKING_CRITERION_PR' AND l.status = 'PUBLISHED'
    ) THEN
        RAISE EXCEPTION 'The pronunciation point must be taught by a published lesson';
    END IF;
END $$;
