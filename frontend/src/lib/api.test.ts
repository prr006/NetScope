import {afterEach,describe,it,expect,vi} from 'vitest';import {api} from './api';
afterEach(()=>{vi.unstubAllGlobals()});
describe('API session handling',()=>{it('announces an expired or missing session when the server returns 401',async()=>{vi.stubGlobal('fetch',vi.fn(async()=>new Response(JSON.stringify({error:'Unauthorized'}),{status:401})));const expired=vi.fn();window.addEventListener('netscope:unauthorized',expired);await expect(api('/api/auth/me')).rejects.toThrow('Unauthorized');expect(expired).toHaveBeenCalledOnce();window.removeEventListener('netscope:unauthorized',expired)});});
