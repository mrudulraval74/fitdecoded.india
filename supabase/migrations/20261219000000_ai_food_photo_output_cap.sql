-- Food photos commonly return a short list of dishes. Cap output tokens to reduce runaway responses;
-- ai-proxy automatically retries once with twice the cap if Gemini reports MAX_TOKENS.
update public.app_config
set value = jsonb_set(coalesce(value, '{}'::jsonb), '{food_photo}', '1024'::jsonb, true)
where key = 'ai.max_output_tokens';
