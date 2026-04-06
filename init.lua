box.cfg{
    listen = 3301,
    memtx_memory = 2 * 1024 * 1024 * 1024,
    log_level = 5
}

local space = box.schema.space.create('KV', {
    if_not_exists = true,
    engine = 'memtx'
})

space:format({
    {name = 'key', type = 'string'},
    {name = 'value', type = 'varbinary', is_nullable = true}
})

space:create_index('primary', {
    type = 'tree',
    parts = {'key'},
    if_not_exists = true
})

print('Tarantool 3.2.x initialized successfully')
print('Space KV created with proper schema')