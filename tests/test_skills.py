import json,pathlib,sys,tempfile,unittest
from unittest.mock import patch
ROOT=pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'app/src/main/python'))
from native_worker import transform, catalog, ACTIONS, LIMIT, parse_skill_plan, skill_route, parse_route_choice
from android_bridge import Bridge

class SkillsTests(unittest.TestCase):
    def test_all_skill_examples_and_catalog(self):
        expected={
            'normalize':'bonjour Niko','uppercase':'STUDIO NIKO','lowercase':'studio niko','words':'3','lines':'a\nb\nz','reverse':'okiN','unique_lines':'a\nb','text_metrics':{'characters':16,'words':3,'lines':1,'bytes_utf8':16},'frequency':{'acid':2,'techno':1},'slug':'ete-studio-niko','replace':'Niko Niko',
            'sha256':'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad','base64_encode':'Qm9uam91cg==','base64_decode':'Bonjour','url_encode':'Studio%20Niko%20%26%20cin%C3%A9ma','url_decode':'Studio Niko','html_escape':'&lt;h1&gt;Niko&lt;/h1&gt;','url_parts':{'scheme':'https','host':'example.org','path':'/a','query':'q=1','fragment':''},
            'json':{'x':1},'json_minify':'{"x":1}','json_keys':['a','b'],'json_select':42,'json_to_csv':'nom,score\r\nNiko,10\r\nLéo,8\r\n','csv_to_json':[{'nom':'Niko','score':'10'},{'nom':'Léo','score':'8'}],'csv_profile':{'rows':2,'columns':2,'missing_by_column':[0,1],'header':['nom','score']},'list_unique':[1,2,'a'],
            'stats':{'count':4,'sum':20,'mean':5,'median':5,'min':2,'max':8,'stddev_population':5**.5},'sort_numbers':[1,2,3],'percent_change':{'percent':25},'vat':{'tax':'20.00','total':'120.00'},'budget_balance':{'expenses':'88','balance':'612'},'date_diff':{'days':29},'unit_length':{'value':1,'unit':'in'},'tolerance':{'min':'19.98','max':'20.03','deviation':'0.02','within_spec':True},'ohm':{'ampere':2,'watt':24},
            'audio_delay':{'quarter_ms':413.793103448,'eighth_ms':206.896551724,'sixteenth_ms':103.448275862,'dotted_eighth_ms':310.344827586,'triplet_eighth_ms':137.931034483},'midi_pitch':{'hz':440},'db_gain':{'amplitude_ratio':10**(-6/20),'power_ratio':10**(-6/10)},'track_duration':{'seconds':423.724137931,'minutes':7.062068966},'shutter_angle':{'seconds':.02,'reciprocal':50},'video_size':{'MB':5250,'GB':5.25},'aspect_ratio':{'ratio':'16:9','decimal':1.777777778},'exposure_ev':{'ev100':9.614709844},
            'python_syntax':{'valid':True,'nodes':5,'executed':False},'python_inventory':{'imports':['math'],'functions':['f'],'classes':[],'executed':False},'html_structure':{'structure_valid':True,'functional_test':False},'code_metrics':{'lines':3,'nonblank':3,'characters':32},'project_manifest':None,'secret_scan':{'findings':[],'exhaustive':False},'check_sha256':{'match':True}}
        import hashlib
        expected.update({'hex_encode':'4e696b6f','hex_decode':'Niko','sha512':hashlib.sha512(b'abc').hexdigest(),'json_type':{'type':'array','length':2},'rms':{'rms':3.535533906},'temperature_convert':{'value':0,'unit':'C'},'sample_count':{'samples':96000,'rate':48000},'frequency_midi':{'note':69,'nearest':69},'frame_count':{'frames':250},'pixels_megapixels':{'pixels':12000000,'megapixels':12},'crop_factor':{'equivalent_mm':52.5},'resistance_series':{'ohms':60}})
        expected.update(json.loads("{\"bpm_from_beats\":{\"bpm\":120},\"loop_bars\":{\"bars\":4},\"tempo_ratio\":{\"speed\":1.25,\"duration_ratio\":0.8},\"pitch_shift\":{\"hz\":880},\"audio_pcm_size\":{\"bytes\":1920000},\"nyquist\":{\"hz\":24000},\"cents_offset\":{\"cents\":1200},\"db_from_ratio\":{\"db\":6.020599913},\"video_bitrate\":{\"mbps\":100},\"video_duration\":{\"seconds\":10},\"timelapse\":{\"capture_seconds\":598,\"playback_seconds\":12},\"slow_motion\":{\"duration_factor\":4,\"speed_percent\":25},\"pixel_pitch\":{\"micrometers\":6},\"print_ppi\":{\"ppi\":300},\"fov\":{\"degrees\":90},\"exposure_iso\":{\"seconds\":0.0025},\"power_dc\":{\"watts\":24},\"pressure\":{\"pa\":200},\"density\":{\"kg_m3\":2000},\"circle_area\":{\"area\":12.566370614},\"cylinder_volume\":{\"volume\":6.283185307},\"linear_interp\":{\"y\":30},\"torque\":{\"nm\":10},\"resistance_parallel\":{\"ohms\":2},\"capacitance_series\":{\"capacitance\":2},\"capacitance_parallel\":{\"capacitance\":9},\"json_merge\":{\"a\":1,\"b\":2},\"json_pick\":{\"b\":2},\"csv_column\":[\"2\",\"3\"],\"csv_transpose\":\"a,1\\r\\nb,2\\r\\n\",\"histogram\":{\"min\":0,\"max\":3,\"counts\":[2,2]},\"moving_average\":[2,4,6],\"quantile\":{\"quantile\":7.5},\"pearson\":{\"r\":1},\"linear_fit\":{\"slope\":2,\"intercept\":1},\"weighted_mean\":{\"mean\":17.5},\"date_add\":{\"date\":\"2027-01-01\"},\"date_weekday\":{\"iso\":2,\"day\":\"mardi\"}}"))
        expected.update(json.loads("{\"beat_period\":{\"ms\":500},\"beats_elapsed\":{\"beats\":60},\"bar_duration\":{\"seconds\":2},\"period_frequency\":{\"hz\":100},\"frequency_period\":{\"ms\":20},\"filter_rc_cutoff\":{\"hz\":159.154943092},\"filter_q\":{\"q\":10},\"sample_time\":{\"seconds\":1},\"pcm_bitrate\":{\"bps\":2304000},\"db_power\":{\"db\":20},\"aperture_area\":{\"mm2\":490.873852123},\"exposure_stops\":{\"stops\":2},\"aperture_stops\":{\"stops\":2},\"hyperfocal\":{\"mm\":10050},\"print_width\":{\"cm\":25.4},\"image_resize\":{\"height_px\":1500},\"raw_image_bytes\":{\"bytes\":6220800},\"sensor_diagonal\":{\"mm\":45},\"frame_period\":{\"ms\":40},\"frame_timestamp\":{\"seconds\":10},\"video_pixel_rate\":{\"pixels_per_second\":51840000},\"video_storage_hours\":{\"hours\":1},\"video_speed_percent\":{\"percent\":50},\"screen_diagonal\":{\"inches\":20},\"battery_energy\":{\"wh\":120},\"battery_runtime\":{\"hours\":6},\"electrical_energy\":{\"kwh\":0.5},\"energy_cost\":{\"cost\":5},\"resistive_power\":{\"watts\":24},\"voltage_divider\":{\"voltage\":8},\"rc_time_constant\":{\"seconds\":0.001},\"inductive_reactance\":{\"ohms\":31.415926536},\"capacitive_reactance\":{\"ohms\":3.183098862},\"kinetic_energy\":{\"joules\":9},\"potential_energy\":{\"joules\":98.1},\"mechanical_power\":{\"watts\":20},\"linear_speed\":{\"m_s\":5},\"angular_velocity\":{\"rad_s\":6.283185307},\"rectangle_area\":{\"area\":12},\"box_volume\":{\"volume\":24},\"triangle_area\":{\"area\":12},\"sphere_volume\":{\"volume\":113.097335529},\"measurement_error\":{\"error\":0.2},\"relative_error\":{\"percent\":2},\"tolerance_width\":{\"width\":0.05},\"uncertainty_rss\":{\"uncertainty\":5},\"expanded_uncertainty\":{\"uncertainty\":0.1},\"discount_total\":{\"total\":80},\"margin_percent\":{\"percent\":40},\"proportional_share\":{\"share\":40}}"))
        expected.update(json.loads("{\"text_casefold\":{\"text\":\"strasse\"},\"text_title\":{\"text\":\"Studio Niko\"},\"text_capitalize\":{\"text\":\"Bonjour niko\"},\"text_trim_lines\":{\"text\":\"a\\nb\"},\"text_nonempty_lines\":{\"lines\":[\"a\",\"b\"]},\"text_line_lengths\":{\"lengths\":[3,1]},\"text_longest_line\":{\"line\":\"abc\",\"length\":3},\"text_char_frequency\":{\"counts\":{\"a\":2,\"b\":1}},\"text_unique_words\":{\"words\":[\"acid\",\"techno\"]},\"text_word_lengths\":{\"lengths\":[3,1]},\"text_ascii\":{\"text\":\"Ete\"},\"text_nfc\":{\"text\":\"é\"},\"text_nfd\":{\"text\":\"é\"},\"text_prefix_lines\":{\"text\":\"> a\\n> b\"},\"text_find_literal\":{\"positions\":[1,3],\"count\":2,\"truncated\":false},\"json_reverse_array\":[3,2,1],\"json_slice_array\":[2,3],\"json_concat_arrays\":[1,2,3],\"json_invert_strings\":{\"x\":\"a\",\"y\":\"b\"},\"json_has_keys\":{\"a\":true,\"b\":false},\"json_omit_keys\":{\"b\":2},\"json_object_entries\":[[\"a\",1],[\"b\",2]],\"json_from_entries\":{\"a\":1,\"b\":2},\"json_array_chunk\":[[1,2],[3,4],[5]],\"json_flatten_one\":[1,2,3],\"json_array_index\":{\"value\":\"b\"},\"csv_head\":{\"header\":[\"a\",\"b\"],\"rows\":[[\"1\",\"2\"]]},\"csv_tail\":{\"header\":[\"a\",\"b\"],\"rows\":[[\"3\",\"4\"]]},\"csv_select_columns\":{\"header\":[\"c\",\"a\"],\"rows\":[[\"3\",\"1\"]]},\"csv_filter_equal\":{\"header\":[\"a\",\"b\"],\"rows\":[[\"y\",\"2\"]]},\"geometric_mean\":{\"mean\":2},\"harmonic_mean\":{\"mean\":3},\"sample_variance\":{\"variance\":1},\"interquartile_range\":{\"iqr\":15},\"median_absolute_deviation\":{\"mad\":1},\"coefficient_variation\":{\"percent\":50},\"mean_absolute_error\":{\"mae\":1.5},\"root_mean_square_error\":{\"rmse\":3},\"vector_dot\":{\"dot\":11},\"vector_distance\":{\"distance\":5},\"minmax_scale\":[0,0.5,1],\"zscore_population\":[-1,-1,1,1],\"cumulative_sum\":[1,3,6],\"series_difference\":[3,-1],\"percent_of\":{\"result\":20},\"percentage_points\":{\"points\":15},\"gcd_integer\":{\"gcd\":6},\"lcm_integer\":{\"lcm\":36},\"quadratic_roots_real\":{\"roots\":[2,3]},\"compound_growth\":{\"final\":121}}"))
        self.assertEqual(set(expected),set(ACTIONS)); self.assertEqual(len(expected),200)
        for s in catalog():
            with self.subTest(skill=s['id']):
                self.assertEqual(set(s),{'id','label','category','example','description'})
                result=transform(s['id'],s['example']); e=expected[s['id']]
                if isinstance(e,str):self.assertEqual(result,e)
                elif s['id']=='project_manifest':
                    import hashlib
                    self.assertEqual(json.loads(result),[{'name':n,'bytes':len(v.encode()),'sha256':hashlib.sha256(v.encode()).hexdigest()} for n,v in json.loads(s['example']).items()])
                else:self.assertEqual(json.loads(result),e)
    def test_reject_bad_inputs(self):
        invalid={'base64_decode':'%%%%','json':'NaN','json_select':'{"data":{},"path":["missing"]}','json_to_csv':'[{"a":1},{"b":2}]','csv_to_json':'a,a\nx,y','csv_profile':'a,b\n1','stats':'[true,2]','percent_change':'{"before":0,"after":1}','vat':'{"net":100,"rate":-2}','date_diff':'{"start":"invalid","end":"2027-01-01"}','tolerance':'{"nominal":1,"lower":2,"upper":1,"measured":1}','ohm':'{"voltage":10,"resistance":0}','midi_pitch':'{"note":128,"a4":440}','shutter_angle':'{"fps":0,"angle":180}','exposure_ev':'{"aperture":0,"seconds":1}','project_manifest':'{"../bad":"x"}','replace':'{"text":"abc","old":"","new":"x"}'}
        for key,value in invalid.items():
            with self.subTest(skill=key),self.assertRaises(ValueError):transform(key,value)
        with self.assertRaises(ValueError):transform('uppercase','x'*(LIMIT+1))
        with self.assertRaises(ValueError):transform('base64_encode','a'*LIMIT)
        with self.assertRaises(ValueError):transform('exec','print(1)')
    def test_new_skill_rejections(self):
        for k,v in [('hex_decode','zz'),('temperature_convert','{"value":-1,"from":"K","to":"C"}'),('sample_count','{"seconds":-1,"rate":48000}'),('frequency_midi','{"hz":0,"a4":440}'),('frame_count','{"seconds":5,"fps":300}'),('pixels_megapixels','{"width":true,"height":2}'),('crop_factor','{"focal_mm":0,"crop":1.5}'),('resistance_series','[-1,2]')]:
            with self.subTest(skill=k),self.assertRaises(ValueError):transform(k,v)
    def test_factory_rejects_bad_inputs(self):
        for key,value in [('json_merge','{"left":{"a":1},"right":{"a":2}}'),('csv_column','{"csv":"a,b\\nx,y","column":"c"}'),('pearson','{"x":[1,1],"y":[2,3]}'),('weighted_mean','{"values":[1,2],"weights":[0,0]}'),('resistance_parallel','[0,3]'),('pitch_shift','{"hz":440,"semitones":121}'),('linear_interp','{"x0":0,"x1":10,"y0":20,"y1":40,"x":11}'),('audio_pcm_size','{"seconds":1,"rate":48000,"bits":7,"channels":2}'),('date_add','{"date":"9999-12-31","days":1}')]:
            with self.subTest(skill=key),self.assertRaises(ValueError):transform(key,value)
    def test_safety_and_boundaries(self):
        self.assertIn("'=1+1",transform('json_to_csv','[{"a":"=1+1"}]'))
        self.assertFalse(json.loads(transform('python_syntax','def x(:'))['valid'])
        self.assertTrue(json.loads(transform('python_syntax','raise RuntimeError("never executed")'))['valid'])
        secret='sk-'+'x'*25
        output=transform('secret_scan','api_key = "'+secret+'"')
        self.assertNotIn(secret,output);self.assertEqual(len(json.loads(output)['findings']),1)
        self.assertTrue(json.loads(transform('tolerance','{"nominal":20,"lower":-0.02,"upper":0.03,"measured":20.03}'))['within_spec'])
        self.assertFalse(json.loads(transform('tolerance','{"nominal":20,"lower":-0.02,"upper":0.03,"measured":20.031}'))['within_spec'])
    def test_plan_is_strict(self):
        for s in catalog():
            self.assertEqual(parse_skill_plan(' '+s['id']+'\n'),s['id'])
            route=json.loads(skill_route(s['id']))
            self.assertEqual(route['choices'][0],s['id'])
            self.assertEqual(parse_route_choice('1',json.dumps(route['choices'])),s['id'])
            self.assertLessEqual(len(route['choices']),6)
            self.assertLessEqual(len(route['system']),250)
        for s in ('unsupported','shell','stats\nsha256','```stats```',None):
            with self.assertRaises(ValueError):parse_skill_plan(s)
    def test_bounded_bilingual_skill_router(self):
        for prompt,expected in [('Compute descriptive statistics: mean, median and standard deviation','stats'),('Calcule la moyenne et la médiane','stats'),('Tempo BPM delay','audio_delay'),('Contrôle dimensionnel tolérance','tolerance'),('Calcule le solde de mon budget','budget_balance')]:
            route=json.loads(skill_route(prompt));choices=route['choices']
            self.assertIn(expected,choices)
            self.assertEqual(parse_route_choice(str(choices.index(expected)+1),json.dumps(choices)),expected)
        for raw in ('0','7','11','stats','1\n2',None):
            with self.assertRaises(ValueError):parse_route_choice(raw,'["stats"]')
        with self.assertRaises(ValueError):parse_route_choice('2','["stats"]')
        with self.assertRaises(ValueError):parse_route_choice('1','["shell"]')
        with self.assertRaises(ValueError):skill_route('xyzzy')
    def test_statistical_intent_disambiguation(self):
        for prompt,expected in [
            ('Compute descriptive statistics: mean, median and standard deviation','stats'),
            ('Calcule la moyenne et la médiane','stats'),
            ('Statistiques descriptives et écart-type','stats'),
            ('Calculate weighted mean with weights','weighted_mean'),
            ('Calculer la moyenne pondérée','weighted_mean'),
            ('weighted_mean','weighted_mean')]:
            route=json.loads(skill_route(prompt))
            self.assertEqual(route['choices'],[expected])
            self.assertEqual(parse_route_choice('1',json.dumps(route['choices'])),expected)
            for raw in ('0','2'):
                with self.assertRaises(ValueError):parse_route_choice(raw,json.dumps(route['choices']))
        for prompt in ('Compare weighted mean and median','Comparer moyenne pondérée et médiane'):
            choices=json.loads(skill_route(prompt))['choices']
            self.assertIn('stats',choices)
            self.assertIn('weighted_mean',choices)
            self.assertGreater(len(choices),1)
        for prompt in ('mean','moyenne'):
            self.assertGreater(len(json.loads(skill_route(prompt))['choices']),1)
    def test_rc10_all_reject_invalid_types_and_missing_fields(self):
        ids=["beat_period","beats_elapsed","bar_duration","period_frequency","frequency_period","filter_rc_cutoff","filter_q","sample_time","pcm_bitrate","db_power","aperture_area","exposure_stops","aperture_stops","hyperfocal","print_width","image_resize","raw_image_bytes","sensor_diagonal","frame_period","frame_timestamp","video_pixel_rate","video_storage_hours","video_speed_percent","screen_diagonal","battery_energy","battery_runtime","electrical_energy","energy_cost","resistive_power","voltage_divider","rc_time_constant","inductive_reactance","capacitive_reactance","kinetic_energy","potential_energy","mechanical_power","linear_speed","angular_velocity","rectangle_area","box_volume","triangle_area","sphere_volume","measurement_error","relative_error","tolerance_width","uncertainty_rss","expanded_uncertainty","discount_total","margin_percent","proportional_share"]
        by_id={s['id']:s for s in catalog()}
        for key in ids:
            sample=json.loads(by_id[key]['example']); first=next(iter(sample))
            for bad in ({**sample,first:True},{k:v for k,v in sample.items() if k!=first}):
                with self.subTest(skill=key,bad=bad),self.assertRaises(ValueError):
                    transform(key,json.dumps(bad))
        for key,bad in [('frequency_period',{'hz':0}),('discount_total',{'price':100,'discount_percent':101}),('tolerance_width',{'lower':2,'upper':1}),('pcm_bitrate',{'rate':48000,'bits':7,'channels':2}),('proportional_share',{'total':100,'part':6,'weight_sum':5})]:
            with self.subTest(skill=key),self.assertRaises(ValueError):transform(key,json.dumps(bad))
    def test_rc11_input_limits_and_invalid_cases(self):
        ids=["text_casefold","text_title","text_capitalize","text_trim_lines","text_nonempty_lines","text_line_lengths","text_longest_line","text_char_frequency","text_unique_words","text_word_lengths","text_ascii","text_nfc","text_nfd","text_prefix_lines","text_find_literal","json_reverse_array","json_slice_array","json_concat_arrays","json_invert_strings","json_has_keys","json_omit_keys","json_object_entries","json_from_entries","json_array_chunk","json_flatten_one","json_array_index","csv_head","csv_tail","csv_select_columns","csv_filter_equal","geometric_mean","harmonic_mean","sample_variance","interquartile_range","median_absolute_deviation","coefficient_variation","mean_absolute_error","root_mean_square_error","vector_dot","vector_distance","minmax_scale","zscore_population","cumulative_sum","series_difference","percent_of","percentage_points","gcd_integer","lcm_integer","quadratic_roots_real","compound_growth"]
        invalid=json.loads("{\"text_prefix_lines\":\"{\\\"text\\\":\\\"a\\\",\\\"prefix\\\":1}\",\"text_find_literal\":\"{\\\"text\\\":\\\"a\\\",\\\"needle\\\":\\\"\\\"}\",\"json_reverse_array\":\"{\\\"a\\\":1}\",\"json_slice_array\":\"{\\\"data\\\":[1],\\\"start\\\":1,\\\"end\\\":0}\",\"json_concat_arrays\":\"{\\\"left\\\":1,\\\"right\\\":[]}\",\"json_invert_strings\":\"{\\\"a\\\":\\\"x\\\",\\\"b\\\":\\\"x\\\"}\",\"json_has_keys\":\"{\\\"data\\\":[],\\\"keys\\\":[\\\"a\\\"]}\",\"json_omit_keys\":\"{\\\"data\\\":{\\\"a\\\":1},\\\"keys\\\":[\\\"b\\\"]}\",\"json_object_entries\":\"[1]\",\"json_from_entries\":\"[[\\\"a\\\",1],[\\\"a\\\",2]]\",\"json_array_chunk\":\"{\\\"data\\\":[1],\\\"size\\\":0}\",\"json_flatten_one\":\"[1]\",\"json_array_index\":\"{\\\"data\\\":[],\\\"index\\\":0}\",\"csv_head\":\"{\\\"csv\\\":\\\"a,b\\\\n1\\\",\\\"count\\\":1}\",\"csv_tail\":\"{\\\"csv\\\":\\\"a,b\\\\n1,2\\\",\\\"count\\\":-1}\",\"csv_select_columns\":\"{\\\"csv\\\":\\\"a,b\\\\n1,2\\\",\\\"columns\\\":[\\\"z\\\"]}\",\"csv_filter_equal\":\"{\\\"csv\\\":\\\"a,b\\\\n1,2\\\",\\\"column\\\":\\\"z\\\",\\\"value\\\":\\\"1\\\"}\",\"geometric_mean\":\"[0,1]\",\"harmonic_mean\":\"[-1,2]\",\"sample_variance\":\"[1]\",\"interquartile_range\":\"[1]\",\"median_absolute_deviation\":\"[]\",\"coefficient_variation\":\"[-1,1]\",\"mean_absolute_error\":\"{\\\"actual\\\":[1],\\\"predicted\\\":[2,3]}\",\"root_mean_square_error\":\"{\\\"actual\\\":[],\\\"predicted\\\":[]}\",\"vector_dot\":\"{\\\"x\\\":[1],\\\"y\\\":[1,2]}\",\"vector_distance\":\"{\\\"x\\\":[],\\\"y\\\":[]}\",\"minmax_scale\":\"[2,2]\",\"zscore_population\":\"[1]\",\"cumulative_sum\":\"[]\",\"series_difference\":\"[1]\",\"percent_of\":\"{\\\"value\\\":true,\\\"percent\\\":25}\",\"percentage_points\":\"{\\\"before\\\":20,\\\"after\\\":\\\"35\\\"}\",\"gcd_integer\":\"{\\\"a\\\":0,\\\"b\\\":0}\",\"lcm_integer\":\"{\\\"a\\\":-1,\\\"b\\\":2}\",\"quadratic_roots_real\":\"{\\\"a\\\":0,\\\"b\\\":1,\\\"c\\\":1}\",\"compound_growth\":\"{\\\"initial\\\":100,\\\"rate_percent\\\":-101,\\\"periods\\\":2}\"}")
        for key in ids:
            with self.subTest(skill=key,kind='type'),self.assertRaises(ValueError):transform(key,None)
            with self.subTest(skill=key,kind='size'),self.assertRaises(ValueError):transform(key,'x'*(LIMIT+1))
        for key,value in invalid.items():
            with self.subTest(skill=key),self.assertRaises(ValueError):transform(key,value)
        self.assertEqual(json.loads(transform('text_find_literal',json.dumps({'text':'a'*120,'needle':'a'})))['count'],120)
        self.assertEqual(len(json.loads(transform('text_find_literal',json.dumps({'text':'a'*120,'needle':'a'})))['positions']),100)
        self.assertEqual(json.loads(transform('csv_tail',json.dumps({'csv':'a\\n1','count':0})))['rows'],[])
        self.assertEqual(json.loads(transform('quadratic_roots_real','{"a":1,"b":0,"c":1}'))['roots'],[])
    def test_rc12_static_index_and_exact_routes(self):
        import native_worker as nw
        self.assertEqual(len(nw.ROUTE_INDEX),200)
        for skill in catalog():
            with patch('native_worker.route_words',side_effect=AssertionError('normalisation inutile')):
                route=json.loads(skill_route(' '+skill['id'].upper()+' '))
            self.assertTrue(route['exact'])
            self.assertEqual(route['choices'],[skill['id']])
        for prompt in ('Calcule la moyenne et la médiane','Compute descriptive statistics: mean, median and standard deviation','Tempo BPM delay','mean','Comparer moyenne pondérée et médiane'):
            with patch('native_worker.route_words',wraps=nw.route_words) as tokenize:
                route=json.loads(skill_route(prompt))
                self.assertEqual(tokenize.call_count,1)
            self.assertFalse(route['exact'])
        with self.assertRaises(ValueError):skill_route('shell')
    def test_chain_persistence_and_no_network(self):
        with tempfile.TemporaryDirectory() as d:
            bridge=Bridge(d);steps=[{'tool':'niko-python','action':'csv_to_json','input':'a,b\nx,y'},{'tool':'niko-python','action':'json_minify'},{'tool':'niko-python','action':'sha256'}]
            body=json.dumps({'steps':steps})
            with patch('socket.socket',side_effect=AssertionError('network')),patch('subprocess.run',side_effect=AssertionError('process')):
                r=json.loads(bridge.request('/api/run',body))
            self.assertTrue(r['value']['ok']);self.assertEqual(r['value']['output'],transform('sha256','[{"a":"x","b":"y"}]'))
            self.assertEqual(json.loads(bridge.request('/api/workflow',body))['status'],200)
            restored=Bridge(d);self.assertEqual(json.loads(restored.request('/api/workflow'))['value']['steps'],steps)
            status=json.loads(restored.request('/api/status'))['value'];self.assertEqual(len(status['skills']),200);self.assertEqual(len(status['tools']),1);self.assertEqual(len(status['logs']),3)
    def test_ui_and_java_wiring(self):
        java=(ROOT/'app/src/main/java/fr/studioniko/automation/LocalAi.java').read_text();self.assertIn('callAttr("parse_route_choice",result,choices.toString())',java);self.assertIn('skillPlanning?1:',java)
        main=(ROOT/'app/src/main/java/fr/studioniko/automation/MainActivity.java').read_text();self.assertIn('/api/local-ai/plan-skill',main)
        page=(ROOT/'app/src/main/assets/index.html').read_text();self.assertNotIn('CARTE DES MOTEURS',page);self.assertNotIn('10 OUTILS + PYTHON',page)
if __name__=='__main__':unittest.main()
